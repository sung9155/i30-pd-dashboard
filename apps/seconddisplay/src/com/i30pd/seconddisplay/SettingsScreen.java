package com.i30pd.seconddisplay;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** 설정, the whole screen in the activity's own window (immersive, no margins, as the pages): the dashboard settings'
 *  look (PitRenderer.settingsColumn / catCell: the categories as 0xff101315 cells, the open one 0xff1c303b with a 4 dp
 *  accent edge, a line before the pane; the rows are Sheet's) under a header like the page bar (PhoneBar's strip, its
 *  cut-corner button). Landscape: the groups on the left, the open group's rows on the right. Portrait: the groups as a
 *  list; a tap opens one, back (the header's or the phone's) returns to the list. Turning keeps the group and its scroll.
 *  A change (refresh) replaces only the rows whose text changed; a row added or gone rebuilds the pane at the same scroll. */
final class SettingsScreen extends FrameLayout {
    /** A group's rows in Sheet's row text ("## " heading, "ⓘ " note, "name: value", "▶ " lit) and what a tap does (null: none). */
    interface Rows{void rows(int group,List<String> items,List<Runnable> acts);}
    /** A row that is a whole view (업데이트's cards, UpdateCard): put as its act, its row text only the key a refresh compares. */
    abstract static class Card implements Runnable{
        /** Where it goes: with the others (scrolls), or 엔진음's fixed places (portrait: over and under them; landscape: the left column, 탭 over the rows). */
        int zone;
        Card(){}
        Card(int zone){this.zone=zone;}
        public void run(){}abstract View view(Sheet look);
        /** The row text a refresh compares; "rows" text; "tap" with a value (false: not one it takes). */
        String key(){return "";}
        String row(){return null;}
        boolean tap(String v){return false;}}
    static final int BODY=0,HEAD=1,TABS=2,FOOT=3,SIDE=4;   // SIDE: under the FOOT, beside each other in portrait
    static final String[] NAMES={"화면 · 밤","문제 신고 · 앱 정보","알림","연결 · 주행 기록","소리","플로팅","정비 기록 · 백업","업데이트","차 화면","엔진음"};
    static final int SOUND=4,FLOAT=5,BACKUP=6,UPDATE=7,CAR=8,ENGINE=9,APP=1;   // ENGINE: a page of 소리's, not in the list
    /** The groups as listed under their headings (owner 12-10 점검 5단계: 이 폰 / 차로 보내는 설정 / 앱); a group's number stays
     *  (settings:N, the kept scroll). Negative: a heading, HEADS[-1-n]. */
    static final int[] ORDER={-1,0,2,3,-2,CAR,FLOAT,SOUND,BACKUP,-3,UPDATE,APP};
    static final String[] HEADS={"이 폰","차로 보내는 설정","앱"};
    /** 몇 개 중 하나 (5 or fewer) as chips in a row (점검 5단계, P6): the name over them, the chosen one lit; lit name: changed here. */
    static class Chips extends Card {
        final String name;final String[] names;final int sel;final boolean lit;final MainActivity.Pick pick;
        Chips(String name,String[] names,int sel,boolean lit,MainActivity.Pick pick){this.name=name;this.names=names;this.sel=sel;this.lit=lit;this.pick=pick;}
        /** At the page's foot: no name over it. */
        Chips foot(){zone=SIDE;return this;}
        @Override String key(){StringBuilder b=new StringBuilder("chips:").append(name).append(':').append(sel).append(lit?"*":"");for(String n:names)b.append('|').append(n);return b.toString();}
        View view(Sheet look){
            LinearLayout v=new LinearLayout(look.activity());v.setOrientation(LinearLayout.VERTICAL);
            if(name.length()>0&&zone!=SIDE){TextView n=look.label(name,15,lit?Sheet.BLUE:Sheet.MUTED,true);n.setPadding(look.px(2),look.px(8),0,look.px(6));v.addView(n);}   // "": the heading over it names it
            LinearLayout r=new LinearLayout(look.activity());r.setOrientation(LinearLayout.HORIZONTAL);r.setBaselineAligned(false);   // a folded name must not push its chip down
            for(int i=0;i<names.length;i++){final int k=i;boolean on=i==sel;TextView c=look.label(names[i],zone==SIDE&&names.length>2&&com.veloster.vehicle.PhoneText.tr(names[i]).length()>7?11:names.length>3?13:14,on?Sheet.DARK_INK:Sheet.WHITE,true);c.setGravity(Gravity.CENTER);c.setMaxLines(2);   // a long name folds (English 배기: "Resonator delete" was cut)
                c.setBackgroundDrawable(Sheet.press(look.new Box(col(on?Sheet.BLUE:Sheet.PANEL),on?col(Sheet.BLUE):0,false,false),look.new Box(col(Sheet.PANEL_ON),col(Sheet.BLUE),false,false)));   // the chosen one filled with the accent, dark ink (owner 12-14: its grey ink read as off)
                if(!on)c.setOnClickListener(new OnClickListener(){public void onClick(View x){pick.picked(k);}});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,look.px(44),1);if(i>0)lp.leftMargin=look.px(6);r.addView(c,lp);}
            v.addView(r);LinearLayout.LayoutParams vl=new LinearLayout.LayoutParams(-1,-2);vl.bottomMargin=look.px(6);v.setLayoutParams(vl);return v;
        }
    }
    private final MainActivity a;private final Rows src;private final Sheet look;private final float dp;
    /** The open group; portrait: list = the group list shown instead of it. */
    int group;boolean list=true;
    private boolean land,built;
    private ScrollView pane;private LinearLayout rows;private List<String> shown=new ArrayList<String>();private List<Runnable> acts=new ArrayList<Runnable>();
    private final int[] scroll=new int[NAMES.length];
    /** Each row's view, wherever it is (Card.zone); 엔진음's fixed boxes. */
    private final List<View> views=new ArrayList<View>();private LinearLayout headBox,tabBox,footBox,sideBox;
    /** A finger is on a slider (EnginePage): the rows wait for it. */
    boolean sliding;
    /** A group sent to the car: the [차에 적용] bar under its rows, its state as a word in the header. */
    private ApplyBar bar;private TextView chip;

    SettingsScreen(MainActivity a,Rows src){super(a);this.a=a;this.src=src;look=new Sheet(a,null);dp=a.getResources().getDisplayMetrics().density;
        setClickable(true);   // taps stop here, not on the page under it
    }
    private static int col(int c){return Sheet.col(c);}

    boolean open(){return getVisibility()==VISIBLE&&getParent()!=null;}
    /** Shows group g (portrait: inside it), or the list in portrait when g < 0. */
    void show(int g){
        keep();
        if(g==ENGINE)a.engine.ready();if(g>=0){group=g;list=false;}else list=true;
        setVisibility(VISIBLE);a.board.setVisibility(INVISIBLE);a.board.carCovered();build();   // the page under it stops drawing (its frame chain lives in onDraw) and comes back on close
    }
    /** Group g's rows are on the screen. */
    boolean at(int g){return open()&&group==g&&(land||!list);}
    /** Back: portrait inside a group → the list; else closes. false: not open. */
    boolean back(){
        if(!open())return false;
        if(group==ENGINE&&!list){show(SOUND);return true;}
        if((!land||group==FLOAT)&&!list){keep();list=true;build();return true;}   // landscape 플로팅 alone (wide): back to the groups
        keep();setVisibility(GONE);a.board.setVisibility(VISIBLE);a.board.carCovered();return true;
    }
    /** Colours changed (테마): everything again, same group and scroll. */
    void restyle(){if(open()){keep();build();}}
    private void keep(){if(pane!=null)scroll[group]=pane.getScrollY();}

    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        super.onSizeChanged(w,h,ow,oh);
        final boolean nowLand=w>=h;
        if(nowLand!=land||!built)post(new Runnable(){public void run(){keep();if(land&&!nowLand&&built)list=false;build();}});   // turned: the group seen stays open, at its scroll
    }

    private void build(){
        int w=getWidth()>0?getWidth():getResources().getDisplayMetrics().widthPixels,h=getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels;
        land=w>=h;built=getWidth()>0;
        com.veloster.vehicle.NewMarks.tick(-1,0,false,true,land||!list?com.veloster.vehicle.NewMarks.PHONE+group:-1,0);a.newSave.run();
        removeAllViews();pane=null;rows=null;sliding=false;
        setBackgroundColor(col(0xff000000|Sheet.COVER));
        int sl=0,st=0,sr=0;   // a notch or hole kept clear, as the page bar (Board.insets)
        if(android.os.Build.VERSION.SDK_INT>=28){android.view.WindowInsets wi=getRootWindowInsets();android.view.DisplayCutout dc=wi==null?null:wi.getDisplayCutout();
            if(dc!=null){sl=dc.getSafeInsetLeft();st=dc.getSafeInsetTop();sr=dc.getSafeInsetRight();}}
        LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
        // header: the page bar's strip, ‹ as its cut-corner button, the title
        int barH=Math.round(Pages.barDp(Math.min(w,h)/dp)*dp);
        LinearLayout head=new LinearLayout(a);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(col(0xff090b0c));head.setPadding(sl+look.px(8),st,sr+look.px(8),0);
        TextView bk=look.label("‹",24,Sheet.WHITE,true);bk.setGravity(Gravity.CENTER);
        bk.setBackgroundDrawable(Sheet.press(look.new Box(col(0xff111415),col(Sheet.LINE),true,false),look.new Box(col(Sheet.PANEL_ON),col(Sheet.BLUE),true,false)));
        bk.setOnClickListener(new OnClickListener(){public void onClick(View v){back();}});bk.setContentDescription(com.veloster.vehicle.PhoneText.tr("뒤로"));
        head.addView(bk,new LinearLayout.LayoutParams(look.px(56),barH-look.px(12)));
        boolean wide=land&&(group==FLOAT||group==ENGINE)&&!list;   // landscape 플로팅, 엔진음: the whole width, no group list (owner 12-10 점검 4단계)
        TextView title=look.label((!land||wide)&&!list?NAMES[group]:"설정",19,Sheet.WHITE,true);title.setSingleLine(true);title.setPadding(look.px(14),0,0,0);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        chip=null;bar=null;
        if((land||!list)&&a.barSrc(group)!=null){chip=look.label("",12,Sheet.MUTED,true);chip.setSingleLine(true);chip.setPadding(look.px(8),look.px(4),look.px(8),look.px(4));head.addView(chip);}
        root.addView(head,new LinearLayout.LayoutParams(-1,st+barH));
        root.addView(line(),new LinearLayout.LayoutParams(-1,Math.max(1,look.px(1))));
        View body;
        if(wide){body=pane();body.setPadding(sl,0,sr,0);}
        else if(land){LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.HORIZONTAL);b.setPadding(sl,0,sr,0);
            b.addView(tabs(true),new LinearLayout.LayoutParams(look.px(240),-1));
            b.addView(line(),new LinearLayout.LayoutParams(Math.max(1,look.px(1)),-1));
            b.addView(pane(),new LinearLayout.LayoutParams(0,-1,1));body=b;}
        else body=list?tabs(false):pane();
        if(!land)body.setPadding(sl,0,sr,0);
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        addView(root,new LayoutParams(-1,-1));
    }
    private View line(){View v=new View(a);v.setBackgroundColor(col(Sheet.LINE));return v;}
    /** The badge on a group's row (변경됨 N, 새 버전), kept to be updated by refresh. */
    private final TextView[] badges=new TextView[NAMES.length];private TextView status;
    /** The groups as the dashboard's categories under their headings, the car's state on top; landscape: the open one lit. */
    private View tabs(final boolean land){
        LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(look.px(12),look.px(12),look.px(12),look.px(12));
        status=look.label("",14,Sheet.WHITE,true);status.setSingleLine(true);status.setGravity(Gravity.CENTER_VERTICAL);status.setPadding(look.px(12),0,look.px(12),0);
        status.setBackgroundDrawable(look.new Box(col(0xff0b1013),col(Sheet.LINE),false,false));l.addView(status,new LinearLayout.LayoutParams(-1,look.px(40)));
        java.util.Arrays.fill(badges,null);View open=null;
        for(int o=0;o<ORDER.length;o++){
            if(ORDER[o]<0){TextView h=look.label(HEADS[-1-ORDER[o]],13,Sheet.MUTED,true);h.setPadding(look.px(2),look.px(14),0,look.px(6));l.addView(h);continue;}
            final int g=ORDER[o];boolean on=land&&(g==group||g==SOUND&&group==ENGINE);
            LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.HORIZONTAL);c.setGravity(Gravity.CENTER_VERTICAL);c.setPadding(look.px(16),0,look.px(14),0);
            TextView n=look.label(NAMES[g],17,on?Sheet.BLUE:Sheet.WHITE,true);n.setSingleLine(true);if(!on&&com.veloster.vehicle.NewMarks.cat(com.veloster.vehicle.NewMarks.PHONE+g)){c.addView(n,new LinearLayout.LayoutParams(-2,-2));c.addView(look.new Mark(),look.mk());c.addView(new View(a),new LinearLayout.LayoutParams(0,1,1));}else c.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            TextView b=look.label("",11,Sheet.DARK_INK,true);b.setPadding(look.px(7),look.px(2),look.px(7),look.px(2));b.setVisibility(GONE);c.addView(b);badges[g]=b;
            if(!land)c.addView(look.label("›",20,Sheet.MUTED,true),new LinearLayout.LayoutParams(-2,-2){{leftMargin=look.px(8);}});
            c.setBackgroundDrawable(Sheet.press(new Cat(on),new Cat(true)));
            c.setOnClickListener(new OnClickListener(){public void onClick(View v){if(g!=group||!land||g==FLOAT)show(g);}});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,look.px(50));lp.bottomMargin=look.px(6);l.addView(c,lp);if(on)open=c;}
        syncList();
        final ScrollView s=new ScrollView(a);s.addView(l);
        if(land&&open!=null){final View on=open;s.post(new Runnable(){public void run(){s.scrollTo(0,Math.max(0,on.getTop()-(s.getHeight()-on.getHeight())/2));}});}   // the open group in view
        return s;
    }
    /** The car's line and the badges again (the car's answers, a change, a new version). */
    private void syncList(){
        if(status==null)return;int wait=0,go=0;for(Edits.Edit e:a.edits.pending){go++;if(e.waiting)wait++;}
        String st=com.veloster.vehicle.PhoneText.tr(a.link!=null?"● 차 연결됨":"○ 차 연결 없음");
        if(wait>0)st+=" · "+com.veloster.vehicle.PhoneText.tr("정차 시 적용")+" "+wait;else if(go>0)st+=" · "+com.veloster.vehicle.PhoneText.tr(a.link!=null?"전송 중":"연결 시 적용")+" "+go;
        status.setText(st);status.setTextColor(col(a.link!=null?ApplyBar.GREEN:Sheet.MUTED));
        for(int g=0;g<NAMES.length;g++){TextView b=badges[g];if(b==null)continue;String t=null;int c=ApplyBar.AMBER;
            ApplyBar.Src src=a.barSrc(g);if(src!=null){ApplyState x=src.state();if(x.state==ApplyState.CHANGED)t="변경됨 "+x.n;}
            if(g==UPDATE&&a.newUpdate()!=null){t="새 버전";c=Sheet.BLUE;}
            if(g==APP&&com.veloster.diagnostics.Report.fresh(ReportUi.dir(a))>0){t="답변 도착";c=Sheet.BLUE;}
            if(t==null){b.setVisibility(GONE);continue;}
            b.setText(com.veloster.vehicle.PhoneText.tr(t));b.setVisibility(VISIBLE);b.setBackgroundDrawable(look.new Box(col(c),0,false,false));}
    }
    private FloatPane floatPane;
    private View pane(){
        ApplyBar.Src bs=a.barSrc(group);if(group==ENGINE)return engine(bs);View v=pane0();if(bs==null)return v;
        LinearLayout w=new LinearLayout(a);w.setOrientation(LinearLayout.VERTICAL);w.addView(v,new LinearLayout.LayoutParams(-1,0,1));
        bar=new ApplyBar(a,bs,false);w.addView(bar,new LinearLayout.LayoutParams(-1,-2));syncChip();return w;
    }
    private LinearLayout box(int l,int t,int r,int b){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);v.setPadding(look.px(l),look.px(t),look.px(r),look.px(b));return v;}
    /** 엔진음 (EnginePage): 폰 | 차 and the tabs over the rows, 미리듣기 · 켬 · 크기 (차: [차에 적용]) under them; landscape: all but the tabs in a column on the left. */
    private View engine(ApplyBar.Src bs){
        LinearLayout w=new LinearLayout(a),left;tabBox=box(14,10,14,0);
        if(land){headBox=footBox=left=box(12,10,12,4);sideBox=null;LinearLayout col=box(0,0,0,0),right=box(0,0,0,0);View body=pane0();   // the boxes first: pane0 fills them
            ScrollView ls=new ScrollView(a);ls.addView(left);col.addView(ls,new LinearLayout.LayoutParams(-1,0,1));
            right.addView(tabBox);right.addView(body,new LinearLayout.LayoutParams(-1,0,1));if(bs!=null)right.addView(bar=new ApplyBar(a,bs,true),new LinearLayout.LayoutParams(-1,-2));   // here: under the left column it covered 크기
            w.addView(col,new LinearLayout.LayoutParams(look.px(272),-1));w.addView(line(),new LinearLayout.LayoutParams(Math.max(1,look.px(1)),-1));w.addView(right,new LinearLayout.LayoutParams(0,-1,1));}
        else{w.setOrientation(LinearLayout.VERTICAL);headBox=box(14,12,14,0);footBox=box(14,8,14,4);footBox.setBackgroundColor(col(0xff090b0c));sideBox=new LinearLayout(a);sideBox.setGravity(Gravity.CENTER_VERTICAL);View body=pane0();
            footBox.addView(sideBox);
            w.addView(headBox);w.addView(tabBox);w.addView(body,new LinearLayout.LayoutParams(-1,0,1));w.addView(line(),new LinearLayout.LayoutParams(-1,Math.max(1,look.px(1))));w.addView(footBox);
            if(bs!=null)w.addView(bar=new ApplyBar(a,bs,true),new LinearLayout.LayoutParams(-1,-2));}
        if(bar!=null)syncChip();return w;
    }
    /** The rows from their first one (another tab, another list). */
    void top(){if(pane!=null&&open()){refresh();pane.scrollTo(0,0);}}
    /** The header's word: the bar's state (변경됨 N, 정차 시 적용, 차와 같음; none without the car). */
    private void syncChip(){if(chip==null)return;ApplyState st=a.barSrc(group).state();String w=ApplyBar.chip(st);chip.setVisibility(w.length()>0?VISIBLE:GONE);
        chip.setText(com.veloster.vehicle.PhoneText.tr(w));int c=ApplyBar.chipColor(st);chip.setTextColor(col(c));
        chip.setBackgroundDrawable(look.new Box(0,col(Sheet.LINE),false,false));}
    private View pane0(){
        if(group==FLOAT){if(floatPane==null)floatPane=new FloatPane(a,a.floatSet);View v=floatPane.build(land);pane=floatPane.scroll();rows=null;   // 플로팅: the window over its controls
            final int y=scroll[group];final ScrollView p=pane;p.post(new Runnable(){public void run(){p.scrollTo(0,y);}});return v;}
        pane=new ScrollView(a);rows=new LinearLayout(a);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(look.px(14),look.px(group==ENGINE?0:12),look.px(14),look.px(16));
        pane.addView(rows);
        List<String> it=new ArrayList<String>();List<Runnable> ac=new ArrayList<Runnable>();src.rows(group,it,ac);fill(it,ac);
        final int y=scroll[group];final ScrollView p=pane;p.post(new Runnable(){public void run(){p.scrollTo(0,y);}});
        return pane;
    }
    private void fill(List<String> it,List<Runnable> ac){
        for(View v:views)if(v.getParent()!=null)((ViewGroup)v.getParent()).removeView(v);views.clear();acts=ac;shown=it;
        for(int i=0;i<it.size();i++){View v=row(it.get(i),i);views.add(v);int z=group==ENGINE&&ac.get(i) instanceof Card?((Card)ac.get(i)).zone:BODY;
            if(z==SIDE&&sideBox!=null)sideBox.addView(v,side(sideBox.getChildCount()));else if(z==FOOT&&sideBox!=null)footBox.addView(v,0);else (z==BODY?rows:z==HEAD?headBox:z==TABS?tabBox:footBox).addView(v);}}
    private LinearLayout.LayoutParams side(int i){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,i==0&&group==ENGINE&&!a.engine.phone?1.3f:1);if(i>0)p.leftMargin=look.px(10);return p;}
    private View row(String s,final int i){
        if(acts.get(i) instanceof Card)return ((Card)acts.get(i)).view(look);
        View.OnClickListener tap=acts.get(i)==null?null:new OnClickListener(){public void onClick(View v){Runnable r=i<acts.size()?acts.get(i):null;if(r!=null)r.run();}};
        look.fresh=group==SOUND&&s.startsWith("엔진음 — ")&&(com.veloster.vehicle.NewMarks.row(com.veloster.vehicle.NewMarks.PHONE+SOUND,0)|com.veloster.vehicle.NewMarks.row(com.veloster.vehicle.NewMarks.PHONE+SOUND,1));
        View v=look.row(s,tap,i==0);if(tap==null)v.setClickable(false);return v;
    }
    /** The open group's rows again: only those whose text changed are replaced; the scroll stays. */
    void refresh(){
        if(sliding)return;
        if(open()&&bar!=null){bar.sync();syncChip();}
        if(open()&&(land||list))syncList();
        if(open()&&group==FLOAT&&floatPane!=null&&rows==null){floatPane.sync();return;}
        if(!open()||rows==null)return;
        List<String> it=new ArrayList<String>();List<Runnable> ac=new ArrayList<Runnable>();src.rows(group,it,ac);
        if(it.size()!=shown.size()){final int y=pane.getScrollY();fill(it,ac);final ScrollView p=pane;p.post(new Runnable(){public void run(){p.scrollTo(0,y);}});return;}
        List<String> old=shown;acts=ac;shown=it;
        for(int i=0;i<it.size();i++)if(!it.get(i).equals(old.get(i))){   // in its place
            View was=views.get(i),v=row(it.get(i),i);ViewGroup g=(ViewGroup)was.getParent();int k=g.indexOfChild(was);g.removeViewAt(k);if(g==sideBox)g.addView(v,k,side(k));else g.addView(v,k);views.set(i,v);}
    }

    // ---- 시험용 바로가기 "rows" · "tap" (adb, MainActivity.test): the open group's rows as shown, and a tap on one as a finger's ----
    private static final String T=com.veloster.vehicle.TestShortcut.TAG;
    private String text(int i){Runnable r=acts.get(i);
        if(r instanceof Chips){Chips c=(Chips)r;StringBuilder b=new StringBuilder(c.name.isEmpty()?"(chips)":c.name).append(": ").append(c.sel>=0&&c.sel<c.names.length?c.names[c.sel]:"—").append(" [");   // no pick yet (the car's value not known): no crash
            for(int j=0;j<c.names.length;j++)b.append(j>0?"|":"").append(c.names[j]);return b.append(']').toString();}
        String t=shown.get(i);if(r instanceof Card&&((Card)r).row()!=null)return ((Card)r).row();return r instanceof Card?"(card) "+t:t;}
    /** A row's name and value: "name: value" or "name — value" (a row that opens a sheet). */
    private static int split(String t){int a=t.indexOf(": "),b=t.indexOf(" — ");return a<0?b:b<0?a:Math.min(a,b);}
    private static String name(String t){if(t.startsWith("▶ "))t=t.substring(2);int k=split(t);return k>=0?t.substring(0,k):t;}
    private static String value(String t){int k=split(t);return k<0?null:t.substring(k+(t.startsWith(": ",k)?2:3)).replace("›","").trim();}
    private int find(String n){
        for(int i=0;i<shown.size();i++){String m=name(text(i));if(n.equals(String.valueOf(i))||com.veloster.vehicle.TestShortcut.same(n,m)||com.veloster.vehicle.TestShortcut.same(n,com.veloster.vehicle.PhoneText.tr(m)))return i;}
        return -1;}
    /** The rows, one line each: place, text, › when a tap does something. */
    void testRows(){
        if(!open()||rows==null){android.util.Log.i(T,"TEST rows: "+(!open()?"settings not open (rows N)":NAMES[group]+" has its own layout, no rows here"));return;}
        android.util.Log.i(T,"TEST rows "+group+" "+NAMES[group]+": "+shown.size());
        for(int i=0;i<shown.size();i++)android.util.Log.i(T,"TEST row "+i+" \""+text(i)+"\""+(acts.get(i)!=null&&!(acts.get(i) instanceof Card&&((Card)acts.get(i)).row()==null&&!(acts.get(i) instanceof Chips))?" ›":""));
    }
    /** "tap NAME [VALUE]": the row's act as its onClick (a chip row: the chip's pick); with a value already there, nothing. */
    void testTap(String n,String v){
        if(!open()||rows==null){android.util.Log.i(T,"TEST tap: "+(!open()?"settings not open (rows N)":NAMES[group]+" has its own layout"));return;}
        final int i=find(n);if(i<0){android.util.Log.i(T,"TEST tap "+n+": no such row in "+NAMES[group]+" (rows)");return;}
        Runnable r=acts.get(i);final String before=text(i),key=name(before);
        if(r instanceof Chips){Chips c=(Chips)r;int k=-1;
            for(int j=0;j<c.names.length;j++)if(v!=null&&(com.veloster.vehicle.TestShortcut.same(v,c.names[j])||com.veloster.vehicle.TestShortcut.same(v,com.veloster.vehicle.PhoneText.tr(c.names[j]))))k=j;
            if(k<0){android.util.Log.i(T,"TEST tap "+n+": a value, one of "+before);return;}
            if(k==c.sel){android.util.Log.i(T,"TEST tap "+key+": already "+c.names[k]);return;}
            c.pick.picked(k);}
        else if(r instanceof Card&&((Card)r).row()!=null){if(v==null||!((Card)r).tap(v)){android.util.Log.i(T,"TEST tap "+key+": a number (steps of its slider)");return;}}
        else if(r==null||r instanceof Card){android.util.Log.i(T,"TEST tap "+key+": not a button");return;}
        else{String cur=value(before);Boolean want=com.veloster.vehicle.TestShortcut.onOff(v);
            if(v!=null&&cur!=null&&(com.veloster.vehicle.TestShortcut.same(v,cur)||want!=null&&want.equals(com.veloster.vehicle.TestShortcut.onOff(cur)))){android.util.Log.i(T,"TEST tap "+key+": already "+cur);return;}
            r.run();}
        postDelayed(new Runnable(){public void run(){refresh();int j=open()&&rows!=null?find(key.isEmpty()?String.valueOf(i):key):-1;
            android.util.Log.i(T,"TEST tap "+key+": "+shownValue(before)+" -> "+(j>=0?shownValue(text(j)):open()?"(row gone)":"settings closed"));}},300);
    }
    private static String shownValue(String t){String v=value(t);return v!=null?v:t;
    }

    /** A category cell (PitRenderer.catCell): the plain fill, or the lit one with its 4 dp accent edge on the left. */
    private final class Cat extends Drawable {
        final boolean on;final Paint p=new Paint();final android.graphics.RectF rf=new android.graphics.RectF();Cat(boolean on){this.on=on;}
        @Override public void draw(Canvas c){android.graphics.Rect b=getBounds();
            p.setAntiAlias(true);float rad=com.veloster.vehicle.Look.R_CARD*dp;rf.set(b);   // B: a rounded face, the open one lit with an accent dot
            p.setColor(on?com.veloster.vehicle.Look.S3:com.veloster.vehicle.Look.S1);c.drawRoundRect(rf,rad,rad,p);
            if(on){p.setColor(col(Sheet.BLUE));c.drawCircle(b.left+8*dp,b.exactCenterY(),3*dp,p);}}
        @Override public void setAlpha(int x){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
