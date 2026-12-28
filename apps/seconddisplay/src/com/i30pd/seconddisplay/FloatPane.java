package com.i30pd.seconddisplay;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.veloster.vehicle.FloatPanel;
import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.Look;
import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.Telemetry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 설정 → 플로팅 as the dashboard's 플로팅 pane (PitRenderer.drawFloat): the window itself on top (the draft drawn by FloatPanel,
 *  the car's readings when they come, else FloatPanel.example()), the shapes and cells as small pictures, on / off as
 *  switches, the stepped values as the dashboard's snapping sliders. Landscape: the preview left, the controls right;
 *  portrait: the preview above. A change redraws only what shows it (sync): the scroll stays. SoundSheet keeps the draft,
 *  the way-back rule and 차로 보내기. */
final class FloatPane {
    private final MainActivity a;private final SoundSheet s;private final Sheet look;private final float dp;
    /** The cell picked for its value and graph (the preview outlines it). */
    private int cell;
    private ScrollView scroll;private Preview preview;
    private final List<Runnable> syncs=new ArrayList<Runnable>();
    /** The preview shows the car's window now (지금 차) instead of the changed one (바꾼 뒤). */
    private boolean carView;
    FloatPane(MainActivity a,SoundSheet s){this.a=a;this.s=s;look=new Sheet(a,null);dp=a.getResources().getDisplayMetrics().density;}
    private static String tr(String x){return com.veloster.vehicle.PhoneText.tr(x);}
    private static int col(int c){return Sheet.col(c);}
    private int px(float v){return Math.round(v*dp);}
    ScrollView scroll(){return scroll;}

    private Map<String,Object> d(){return s.draftMap();}
    private int get(String k){return SoundSettings.get(d(),FloatSettings.row(k));}
    private int shape(){int v=get("float_shape");return v==FloatPanel.OFF?shown:v;}
    /** The shape the window takes when it is switched on (the last one on, as the dashboard's lastShape). */
    private int shown=FloatPanel.CARD;
    /** Everything a small picture shows but the shape itself. */
    private int lookKey(){int k=0;for(SoundSettings.Row r:FloatSettings.ROWS)if(!r.key.equals("float_shape")&&!r.key.equals("float_hide_button"))k=k*31+SoundSettings.get(d(),r);return k;}
    private void put(String k,int v){carView=false;s.put(FloatSettings.row(k),v);s.open();}

    /** The tabs (owner 12-10 점검 4단계, mock 2): what each holds; the keys light its dot when changed here. */
    static final String[] TABS={"모양","크기","칸 값","색"};
    private int tab;
    private boolean tabChanged(int t){
        for(SoundSettings.Row r:FloatSettings.ROWS){String k=r.key;int at=k.startsWith("float_cell_")||k.startsWith("float_graph_")||k.equals("float_cam_slot")?2
            :k.equals("float_skin")||k.equals("float_dn")||k.startsWith("float_skin_")?3:k.equals("float_size")||k.equals("float_scale")||k.equals("float_alpha")||k.endsWith("_strip")?1:0;
            if(at==t&&SoundSettings.get(d(),r)!=SoundSettings.get(s.car(),r))return true;}
        return false;}
    private LinearLayout body;private int laid=Integer.MIN_VALUE,base;
    /** What the open tab's rows depend on: a change of it lays the tab out again (가사 rows only for the 가사 shape, the colour
     *  tiles only while 계기판 따라 is off, one tile per cell). */
    private int layoutKey(){com.veloster.vehicle.VehicleProfile pr=a.remote.model.profile();
        return ((((tab*2+(shape()==FloatPanel.LYRICS?1:0))*2+(get("float_skin")<0?1:0))*16+FloatPanel.used(shape(),FloatPanel.fitCount(shape(),get("float_count"))))*8+cell)*16+grp
            +(pr.fuel.ordinal()*3+pr.trans.ordinal())*1000003;}   // 칸 값: the cell, its open group and the car's groups (a diesel's DPF, a 6MT's clutch)
    /** 칸 값's open group (an index into FloatPanel.groups, as the car's chooser tabs); -1: the group of the cell's value. */
    private int grp=-1;

    /** The whole group: the preview, the tabs, the open tab's controls, laid out for land(scape). */
    View build(boolean land){
        syncs.clear();laid=Integer.MIN_VALUE;int sh=get("float_shape");if(sh!=FloatPanel.OFF)shown=sh;
        preview=new Preview();View tabs=new Tabs();base=syncs.size();
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(px(14),px(12),px(14),px(16));
        scroll=new ScrollView(a);scroll.addView(body);
        LinearLayout root=new LinearLayout(a);root.setOrientation(land?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(land){LinearLayout right=new LinearLayout(a);right.setOrientation(LinearLayout.VERTICAL);right.addView(tabs,new LinearLayout.LayoutParams(-1,px(44)));right.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            root.addView(preview,new LinearLayout.LayoutParams(0,-1,9));root.addView(right,new LinearLayout.LayoutParams(0,-1,11));}   // 차에 적용: the bar under both (SettingsScreen)
        else{root.addView(preview,new LinearLayout.LayoutParams(-1,px(220)));root.addView(tabs,new LinearLayout.LayoutParams(-1,px(44)));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));}
        sync();
        return root;
    }
    private void open(int t){if(t==tab)return;tab=t;laid=Integer.MIN_VALUE;sync();scroll.scrollTo(0,0);}
    /** The open tab's rows again (its widgets' syncs with them). */
    private void fillTab(){
        while(syncs.size()>base)syncs.remove(syncs.size()-1);body.removeAllViews();LinearLayout c=body;
        switch(tab){
        case 0:
            c.addView(new Toggle("플로팅"){String dotKey(){return "float_shape";}boolean on(){return get("float_shape")!=FloatPanel.OFF;}void flip(){put("float_shape",on()?FloatPanel.OFF:shown);}});
            c.addView(new Toggle("내 앱 버튼 숨김"){String dotKey(){return "float_hide_button";}boolean on(){return get("float_hide_button")!=0;}void flip(){put("float_hide_button",on()?0:1);}});
            heading(c,"모양");
            c.addView(new Pics(FloatPanel.FORMS.length,104,92){
                int sel(){for(int i=0;i<FloatPanel.FORMS.length;i++)if(FloatPanel.FORMS[i]==shape())return i;return -1;}String dotKey(){return "float_shape";}
                String name(int i){return FloatPanel.SHAPE_NAMES[FloatPanel.FORMS[i]];}
                void pic(Canvas g,int i,float w,float h){int f=FloatPanel.FORMS[i],n=FloatPanel.fitCount(f,get("float_count"));SoundSheet.onPanel(d());window(g,f,n,1,w,h,1f,FloatPanel.example());}
                int key(){return lookKey();}
                void tap(int i){int f=FloatPanel.FORMS[i];shown=f;s.put(FloatSettings.row("float_count"),FloatPanel.fitCount(f,get("float_count")));put("float_shape",f);}});
            heading(c,"칸 수");   // B: pills to pick (as the car's 1 · 2 · 4), not a slider
            c.addView(new Chips(0,72){String dotKey(){return "float_count";}String[] names(){int[] cs=FloatPanel.counts(shape());String[] o=new String[cs.length];for(int i=0;i<cs.length;i++)o[i]=String.valueOf(cs[i]);return o;}
                int state(){return super.state()*16+names().length;}   // the shape changes the choices
                int value(){int[] cs=FloatPanel.counts(shape());int n=FloatPanel.fitCount(shape(),get("float_count"));for(int i=0;i<cs.length;i++)if(cs[i]==n)return i;return 0;}
                void pick(int i){put("float_count",FloatPanel.counts(shape())[i]);}});
            if(shape()==FloatPanel.LYRICS){   // the 가사 shape's own rows: only while it is the shape (owner 12-10 점검 4단계)
                heading(c,"가사 막대");
                c.addView(new Chips(0,104){String dotKey(){return "float_lyric_bar";}String[] names(){return FloatSettings.row("float_lyric_bar").names;}
                    int value(){return FloatSettings.row("float_lyric_bar").index(get("float_lyric_bar"));}
                    void pick(int i){put("float_lyric_bar",FloatSettings.row("float_lyric_bar").value(i));}});
                heading(c,"가사 글씨");
                c.addView(new Chips(0,104){String dotKey(){return "float_lyric_size";}String[] names(){return FloatSettings.row("float_lyric_size").names;}
                    int value(){return get("float_lyric_size");}void pick(int i){put("float_lyric_size",i);}});}
            break;
        case 1:
            c.addView(new Stops("크기"){String dotKey(){return "float_size";}String[] names(){return FloatPanel.SIZE_NAMES;}int value(){return get("float_size");}void pick(int i){put("float_size",i);}});
            c.addView(new Stops("배율"){String dotKey(){return "float_scale";}   // what this shape and size take, by 10; a corner dragged on the car (87 %) has a stop of its own
                int[] v(){SoundSheet.onPanel(d());return FloatPanel.scaleStops();}int state(){return java.util.Arrays.hashCode(v())*31+FloatPanel.shownX();}
                String[] names(){int[] v=v();String[] o=new String[v.length];for(int i=0;i<v.length;i++)o[i]=v[i]+" %";return o;}
                int value(){return java.util.Arrays.binarySearch(v(),FloatPanel.shownX());}void pick(int i){put("float_scale",v()[i]);}});
            c.addView(new Stops("투명도"){String dotKey(){return "float_alpha";}String[] names(){return FloatPanel.ALPHA_NAMES;}int value(){return get("float_alpha");}void pick(int i){put("float_alpha",i);}});
            c.addView(new Toggle("음악 띠"){String dotKey(){return "float_music_strip";}boolean on(){return get("float_music_strip")!=0;}void flip(){put("float_music_strip",on()?0:1);}});
            if(FloatSettings.row("float_power_strip")!=null)c.addView(new Toggle("파워 밴드 띠"){String dotKey(){return "float_power_strip";}boolean on(){return get("float_power_strip")!=0;}void flip(){put("float_power_strip",on()?0:1);}});
            break;
        case 2:fillCells(c);
            heading(c,"단속 표시 칸");   // the cell a speed camera takes while the navi warns (FloatPanel.camSlot): 끔, a cell, or the last
            c.addView(new Chips(4,0){String dotKey(){return "float_cam_slot";}
                int u(){return FloatPanel.used(shape(),FloatPanel.fitCount(shape(),get("float_count")));}int state(){return super.state()*16+u();}   // 칸 수 changes the choices
                String[] names(){int u=u();String[] o=new String[u+1];o[0]="끔";for(int i=1;i<u;i++)o[i]=i+"번 칸";o[u]="맨 아래 칸";return o;}
                int value(){int v=get("float_cam_slot"),u=u();return v<0?0:v>=u-1?u:v+1;}
                void pick(int i){int u=u();put("float_cam_slot",i==0?-1:i>=u?FloatSettings.CAM_LAST:i-1);}});
            break;
        default:
            c.addView(new Toggle("계기판 따라"){String dotKey(){return "float_skin";}boolean on(){return get("float_skin")<0;}void flip(){put("float_skin",on()?0:-1);}});
            if(get("float_skin")>=0){   // its own colours: only while 계기판 따라 is off
                c.addView(new Chips(3,0){String dotKey(){return "float_dn";}String[] names(){return FloatSettings.row("float_dn").names;}int value(){return get("float_dn");}boolean dim(){return FloatPanel.round(shape());}void pick(int i){if(!dim()){side=-1;put("float_dn",i);}}});
                swatches(c,"float_skin_day","낮 색",com.veloster.vehicle.DayNight.DAY);swatches(c,"float_skin_night","밤 색",com.veloster.vehicle.DayNight.NIGHT);}
        }
    }
    private void heading(LinearLayout c,String t){c.addView(look.row("## "+t,null,false));}
    /** The side (DayNight.DAY / NIGHT) whose look was picked last: the preview shows that side; -1: as now (자동 / 낮 / 밤). */
    private int side=-1;
    /** 낮 색 / 밤 색 as swatches: the window in its shape now, drawn in each look; dimmed while 계기판 따라 or 원형 게이지. */
    private void swatches(LinearLayout c,final String key,final String name,final int dn){
        c.addView(look.row("## "+name,null,false));
        c.addView(new Pics(FloatSettings.row(key).names.length,96,80){
            int sel(){return get(key);}String dotKey(){return key;}
            String name(int i){return FloatSettings.row(key).names[i];}
            boolean dim(){return get("float_skin")<0||FloatPanel.round(shape());}
            void pic(Canvas g,int i,float w,float h){SoundSheet.onPanel(d());FloatPanel.skin=0;FloatPanel.dn=dn;if(dn==com.veloster.vehicle.DayNight.DAY)FloatPanel.skinDay=i;else FloatPanel.skinNight=i;
                int f=shape();window(g,f,FloatPanel.fitCount(f,get("float_count")),1,w,h,1f,FloatPanel.example());SoundSheet.onPanel(d());}
            int key(){return shape()*31+lookKey();}
            void tap(int i){side=dn;put(key,i);}});
    }
    /** The cells: each drawn as the window draws it, a tap picks it; under them its value and graph. */
    private void fillCells(LinearLayout cells){
        int n=FloatPanel.used(shape(),FloatPanel.fitCount(shape(),get("float_count")));cell=Math.max(0,Math.min(cell,n-1));
        cells.addView(new Pics(n,96,74){int sel(){return cell;}String name(int i){return String.format(java.util.Locale.US,tr("칸 %d"),i+1);}
            void pic(Canvas g,int i,float w,float h){SoundSheet.onPanel(d());int sig=FloatPanel.signal(i,a.remote.model.profile());
                float k=Math.min(1,Math.min(w/FloatPanel.width(FloatPanel.CARD,1,1),h/FloatPanel.height(FloatPanel.CARD,1,1)));
                g.save();g.translate((w-FloatPanel.width(FloatPanel.CARD,1,1)*k)/2,(h-FloatPanel.height(FloatPanel.CARD,1,1)*k)/2);g.scale(k,k);
                FloatPanel.drawCell(g,FloatPanel.CARD,1,FloatPanel.example(),sig,FloatPanel.graphs[i],i,0);g.restore();}
            int key(){int k=get("float_skin")*31+get("float_dn");for(int i=0;i<FloatSettings.MAX_CELLS;i++)k=k*31+get("float_cell_"+i)*7+get("float_graph_"+i);return k;}
            void tap(int i){cell=i;grp=-1;sync();}});
        // the values as the car's chooser has them (owner 12-10: every reading and 계산 값, by group), 자동 first in each group
        com.veloster.vehicle.VehicleProfile pr=a.remote.model.profile();final int[] gs=FloatPanel.groups(pr);
        if(grp<0||grp>=gs.length){SoundSheet.onPanel(d());int want=FloatPanel.groupOf(FloatPanel.signal(cell,pr));grp=0;   // 자동: the group of what it shows now (as the car's chooser)
            for(int t=0;t<gs.length;t++)if(gs[t]==want)grp=t;}
        final int[] vs=gs.length==0?new int[0]:FloatPanel.group(gs[grp],pr);
        cells.addView(new Chips(0,104){String[] names(){String[] o=new String[gs.length];for(int i=0;i<o.length;i++)o[i]=com.veloster.vehicle.Tiles.GROUPS[gs[i]];return o;}
            int value(){return grp;}void pick(int i){grp=i;sync();}});
        cells.addView(new Chips(0,104){String dotKey(){return "float_cell_"+cell;}
            String[] names(){String[] o=new String[vs.length+1];o[0]="자동";for(int i=0;i<vs.length;i++)o[i+1]=FloatPanel.name(vs[i]);return o;}
            int value(){int v=get("float_cell_"+cell);if(v<0)return 0;for(int i=0;i<vs.length;i++)if(vs[i]==v)return i+1;return -1;}
            void pick(int i){put("float_cell_"+cell,i==0?-1:vs[i-1]);}});
        cells.addView(new Chips(4,0){String dotKey(){return "float_graph_"+cell;}String[] names(){return FloatPanel.GRAPH_NAMES;}int value(){SoundSheet.onPanel(d());return FloatPanel.graphsUsed()?get("float_graph_"+cell):-1;}
            boolean dim(){SoundSheet.onPanel(d());return !FloatPanel.graphsUsed();}void pick(int i){if(!dim())put("float_graph_"+cell,i);}});
    }
    /** Everything again from the draft: the tab laid out again when what it holds changed, else the widgets that show something else. */
    void sync(){
        if(preview==null)return;
        int k=layoutKey();if(k!=laid){laid=k;fillTab();}
        for(Runnable r:syncs)r.run();
        preview.invalidate();
    }

    /** The window as the car would draw it, fitted into w x h at most k times its size. */
    private void window(Canvas g,int shape,int n,int size,float w,float h,float most,Telemetry.Sample[] q){
        float fw=FloatPanel.width(shape,n,size),fh=FloatPanel.height(shape,n,size);if(fw<=0||fh<=0)return;
        float k=Math.min(most,Math.min(w/fw,h/fh));g.save();g.translate((w-fw*k)/2,(h-fh*k)/2);g.scale(k,k);
        FloatPanel.drawStill(g,shape,n,size,q,a.remote.model.profile(),android.os.SystemClock.elapsedRealtime());g.restore();
    }

    /** The preview well: 지금 차 / 바꾼 뒤 at the top, the window over a dark ground, the picked cell outlined; a tap on a cell picks it. */
    private final class Preview extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF rr=new RectF();float k,ox,oy,segR;
        Preview(){super(FloatPane.this.a);}
        /** Changed here: 바꾼 뒤 can be picked; else only the car's. */
        private boolean diff(){return !s.changed().isEmpty();}
        private boolean car(){return carView||!diff();}
        @Override protected void onDraw(Canvas g){
            int w=getWidth(),h=getHeight();p.setStyle(Paint.Style.FILL);p.setColor(Look.BG);g.drawRect(0,0,w,h,p);
            rr.set(px(4),px(4),w-px(4),h-px(4));p.setColor(Look.S1);g.drawRoundRect(rr,Look.R_CARD*dp,Look.R_CARD*dp,p);   // B: a rounded face, no lines
            boolean car=car(),diff=diff();Map<String,Object> m=car?s.car():d();
            {String[] seg={a.link!=null?"지금 차":"마지막 차","바꾼 뒤"};float x=px(12),t=px(8),sh=px(24);p.setTextSize(11.5f*dp);p.setTypeface(Typeface.DEFAULT_BOLD);   // 지금 차 / 바꾼 뒤 (mock 2)
                float all=p.measureText(tr(seg[0]))+p.measureText(tr(seg[1]))+px(40);rr.set(x-px(2),t-px(2),x+all+px(2),t+sh+px(2));p.setStyle(Paint.Style.FILL);p.setColor(Look.S2);g.drawRoundRect(rr,rr.height()/2,rr.height()/2,p);   // B: one track, the shown one a filled pill (PitRenderer.drawSeg)
                for(int i=0;i<2;i++){float tw=p.measureText(tr(seg[i]))+px(20);boolean on=(i==0)==car;
                    if(on){rr.set(x,t,x+tw,t+sh);p.setColor(col(Sheet.BLUE));g.drawRoundRect(rr,sh/2,sh/2,p);}
                    text(g,tr(seg[i]),x+tw/2,t+sh/2+4*dp,11.5f,on?Sheet.DARK_INK:i==1&&!diff?ApplyBar.DIM:Sheet.MUTED,Paint.Align.CENTER);x+=tw;}
                segR=x;}
            SoundSheet.onPanel(m);if(side>=0&&FloatPanel.skin>=0)FloatPanel.dn=side;int f=shape(),n=FloatPanel.count,sz=FloatPanel.size;boolean live=a.fresh();
            float fw=FloatPanel.width(f,n,sz),fh=FloatPanel.height(f,n,sz),aw=w-px(24),ah=h-px(72);
            if(fw>0&&fh>0){k=Math.min(1.4f*dp,Math.min(aw/fw,ah/fh));ox=(w-fw*k)/2;oy=px(40)+(ah-fh*k)/2;
                g.save();g.translate(ox,oy);g.scale(k,k);
                FloatPanel.drawStill(g,f,n,sz,live?a.remote.model.snapshot(android.os.SystemClock.uptimeMillis()):FloatPanel.example(),a.remote.model.profile(),android.os.SystemClock.elapsedRealtime());g.restore();
                boolean off=SoundSettings.get(m,FloatSettings.row("float_shape"))==FloatPanel.OFF;
                if(off){p.setColor(0xa0000000|col(0xff040506)&0xffffff);g.drawRect(ox,oy,ox+fw*k,oy+fh*k,p);}
                else if(!car){float[][] cr=FloatPanel.cellRects(f,n,sz);if(cell<cr.length){float[] r=cr[cell];p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*dp);p.setColor(col(Sheet.BLUE));
                    if(FloatPanel.round(f))g.drawCircle(ox+(r[0]+r[2])/2*k,oy+(r[1]+r[3])/2*k,(r[2]-r[0])/2*k,p);else g.drawRect(ox+r[0]*k+dp,oy+r[1]*k+dp,ox+r[2]*k-dp,oy+r[3]*k-dp,p);p.setStyle(Paint.Style.FILL);}}}
            boolean off=SoundSettings.get(m,FloatSettings.row("float_shape"))==FloatPanel.OFF;   // off: dimmed, and the line under it says so
            text(g,off?tr("꺼짐 · 켤 때 이 모양"):tr(live?"실시간 값":"예시 값")+(side>=0&&FloatPanel.skin>=0?" · "+tr(side==com.veloster.vehicle.DayNight.DAY?"낮 색":"밤 색"):"")+" · "+tr("칸을 눌러 값 선택"),px(12),h-px(12),12,off?Sheet.WHITE:Sheet.MUTED,Paint.Align.LEFT);
            if(live)postInvalidateDelayed(250);   // the car's readings move; the example stays still
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&e.getY()<px(36)&&e.getX()<segR){if(diff()){carView=!carView;invalidate();}return true;}   // 지금 차 / 바꾼 뒤
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&k>0&&!car()){SoundSheet.onPanel(d());float[][] cr=FloatPanel.cellRects(shape(),FloatPanel.count,FloatPanel.size);
                float x=(e.getX()-ox)/k,y=(e.getY()-oy)/k;for(int i=0;i<cr.length;i++)if(x>=cr[i][0]&&x<cr[i][2]&&y>=cr[i][1]&&y<cr[i][3]){cell=i;if(tab!=2)open(2);else sync();break;}}
            return true;}
        private void text(Canvas g,String t,float x,float y,float sp,int c,Paint.Align al){p.setColor(col(c));p.setTextSize(sp*dp);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(al);g.drawText(t,x,y,p);}
    }

    /** Small drawn widgets in the dashboard settings' look, each redrawn by sync only when what it shows changed. */
    private abstract class Widget extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF rr=new RectF();int was=Integer.MIN_VALUE;
        Widget(){super(FloatPane.this.a);syncs.add(new Runnable(){public void run(){int v=state()*2+(changed()?1:0);if(v!=was){was=v;requestLayout();invalidate();}}});}
        abstract int state();
        /** The key whose change (from the car's value) puts an amber dot at the top right (null: none). */
        String dotKey(){return null;}
        boolean changed(){String k=dotKey();SoundSettings.Row r=k==null?null:FloatSettings.row(k);return r!=null&&SoundSettings.get(d(),r)!=SoundSettings.get(s.car(),r);}
        @Override protected void dispatchDraw(Canvas g){super.dispatchDraw(g);if(changed()){p.setStyle(Paint.Style.FILL);p.setColor(col(ApplyBar.AMBER));g.drawCircle(getWidth()-5*dp,5*dp,3.5f*dp,p);}}
        /** B: a rounded face; the chosen one lit with a 2 dp accent edge (Sheet.Box). */
        void box(Canvas g,float l,float t,float r,float b,boolean on,boolean dim){
            float rad=Math.min((b-t)/2,Look.R_BTN*dp);rr.set(l,t,r,b);
            p.setStyle(Paint.Style.FILL);p.setColor(col(on?Sheet.PANEL_ON:Sheet.PANEL));g.drawRoundRect(rr,rad,rad,p);
            if(on&&!dim){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*dp);p.setColor(col(Sheet.BLUE));rr.inset(dp,dp);g.drawRoundRect(rr,rad,rad,p);p.setStyle(Paint.Style.FILL);}}
        /** B: a filled pill (the chosen tab, chip or knob). */
        void lit(Canvas g,float l,float t,float r,float b,int fill){float rad=Math.min((b-t)/2,Look.R_BTN*dp);rr.set(l,t,r,b);p.setStyle(Paint.Style.FILL);p.setColor(fill);g.drawRoundRect(rr,rad,rad,p);}
        void text(Canvas g,String t,float x,float y,float sp,int c,boolean bold,Paint.Align al,float max){
            p.setStyle(Paint.Style.FILL);p.setColor(col(c));p.setTextSize(sp*dp);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextAlign(al);
            if(max>0)while(p.measureText(t)>max&&p.getTextSize()>9*dp)p.setTextSize(p.getTextSize()-dp);
            g.drawText(t,x,y,p);}
        int fixedH(int h,int wSpec){return View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY);}
    }
    /** 모양 · 크기 · 칸 값 · 색: B pills, the open one filled with the accent, an amber dot where something changed here. */
    private final class Tabs extends Widget {
        Tabs(){}
        int state(){int k=tab;for(int t=0;t<TABS.length;t++)k=k*2+(tabChanged(t)?1:0);return k;}
        @Override protected void onDraw(Canvas g){int w=getWidth(),h=getHeight();float tw=w/(float)TABS.length;
            p.setStyle(Paint.Style.FILL);p.setColor(Look.BG);g.drawRect(0,0,w,h,p);
            for(int t=0;t<TABS.length;t++){boolean on=t==tab;float cx=tw*t+tw/2;
                lit(g,tw*t+3*dp,4*dp,tw*(t+1)-3*dp,h-4*dp,on?col(Sheet.BLUE):Look.S2);
                text(g,tr(TABS[t]),cx,h/2f+5*dp,14,on?Sheet.DARK_INK:Sheet.MUTED,true,Paint.Align.CENTER,tw-16*dp);
                if(tabChanged(t)){p.setTextSize(14*dp);float x=cx+p.measureText(tr(TABS[t]))/2+6*dp;p.setColor(col(ApplyBar.AMBER));g.drawCircle(x,h/2f-5*dp,3.5f*dp,p);}}}
        @Override public boolean onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_UP)open(Math.max(0,Math.min(TABS.length-1,(int)(e.getX()/(getWidth()/(float)TABS.length)))));return true;}
    }
    /** On / off: the row with its name, a switch at the right (the accent track while on). */
    private abstract class Toggle extends Widget {
        final String name;Toggle(String name){this.name=name;setLayoutParams(lp(48));
            setOnClickListener(new View.OnClickListener(){public void onClick(View v){flip();}});}
        abstract boolean on();abstract void flip();
        int state(){return on()?1:0;}
        @Override protected void onDraw(Canvas g){int w=getWidth(),h=getHeight();boolean on=on();
            box(g,0,0,w,h,false,false);text(g,tr(name),14*dp,h/2f+6*dp,16,Sheet.WHITE,true,Paint.Align.LEFT,w-90*dp);
            float tr=w-14*dp,cy=h/2f;Sheet.drawSwitch(g,p,tr-44*dp,cy-12*dp,tr,cy+12*dp,on,dp);}   // the one switch (Sheet)
    }
    /** A slider that snaps to its stops (PitRenderer.slider): a track, a dot per stop, the knob a chip with the stop's name;
     *  a drag moves it, letting go applies (the dashboard's 손을 떼면 적용). */
    private abstract class Stops extends Widget {
        final String name;int drag=-1;Stops(String name){this.name=name;setLayoutParams(lp(52));}
        abstract String[] names();abstract int value();abstract void pick(int i);
        int state(){return value()*97+names().length;}
        private float x(int i,int n,float l,float r,float kw){return n<=1?(l+r)/2:l+kw/2+(r-l-kw)*i/(n-1);}
        private float kw(String[] ns){float m=0;p.setTextSize(14*dp);p.setTypeface(Typeface.DEFAULT_BOLD);for(String s:ns)m=Math.max(m,p.measureText(tr(s)));return Math.max(m+24*dp,88*dp);}   // one knob width: every track the same length
        @Override protected void onDraw(Canvas g){
            int w=getWidth(),h=getHeight();String[] ns=names();int n=ns.length,v=drag>=0?drag:Math.max(0,Math.min(n-1,value()));
            text(g,tr(name),2*dp,h/2f+6*dp,15,Sheet.MUTED,true,Paint.Align.LEFT,84*dp);
            float l=92*dp,r=w-2*dp,kw=kw(ns),cy=h/2f;
            lit(g,x(0,n,l,r,kw)-2*dp,cy-2*dp,x(n-1,n,l,r,kw)+2*dp,cy+2*dp,Look.S3);   // B: a rounded track, a round dot per stop, the knob an accent pill
            p.setColor(Look.TEXT3);for(int i=0;i<n;i++)g.drawCircle(x(i,n,l,r,kw),cy,3*dp,p);
            float kx=x(v,n,l,r,kw);lit(g,kx-kw/2,cy-18*dp,kx+kw/2,cy+18*dp,col(Sheet.BLUE));text(g,tr(ns[v]),kx,cy+6*dp,14,Sheet.DARK_INK,true,Paint.Align.CENTER,0);}
        @Override public boolean onTouchEvent(MotionEvent e){
            String[] ns=names();int n=ns.length;float l=92*dp,r=getWidth()-2*dp,kw=kw(ns);int best=0;
            for(int i=1;i<n;i++)if(Math.abs(e.getX()-x(i,n,l,r,kw))<Math.abs(e.getX()-x(best,n,l,r,kw)))best=i;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:getParent().requestDisallowInterceptTouchEvent(true);drag=best;invalidate();return true;
                case MotionEvent.ACTION_MOVE:if(best!=drag){drag=best;invalidate();}return true;
                case MotionEvent.ACTION_UP:{int d=drag;drag=-1;if(d>=0&&d!=value())pick(d);else invalidate();return true;}
                default:drag=-1;invalidate();return true;}}
    }
    /** Choices as boxes, cols to a line (0: as many as minW dp fit); the chosen one lit. */
    private abstract class Chips extends Widget {
        final int cols,minW;Chips(int cols,int minW){this.cols=cols;this.minW=minW;setLayoutParams(lp(-2));}
        abstract String[] names();abstract int value();abstract void pick(int i);boolean dim(){return false;}
        int state(){return value()*2+(dim()?1:0);}
        int cols(int w){return cols>0?cols:Math.max(1,(int)(w/(minW*dp)));}
        @Override protected void onMeasure(int ws,int hs){int w=View.MeasureSpec.getSize(ws),n=names().length,c=cols(w),rows=(n+c-1)/c;
            setMeasuredDimension(w,Math.round(rows*44*dp+(rows-1)*6*dp+8*dp));}
        @Override protected void onDraw(Canvas g){String[] ns=names();int c=cols(getWidth()),v=value();boolean dim=dim();float cw=(getWidth()-(c-1)*6*dp)/c;
            for(int i=0;i<ns.length;i++){float l=(i%c)*(cw+6*dp),t=(i/c)*50*dp;boolean lit=i==v&&!dim;
                if(lit)lit(g,l,t,l+cw,t+44*dp,col(Sheet.BLUE));else box(g,l,t,l+cw,t+44*dp,i==v,dim);   // the chosen one filled, as 설정's chips (owner 12-14)

                text(g,tr(ns[i]),l+cw/2,t+28*dp,14,dim?0xff4a565c:lit?Sheet.DARK_INK:Sheet.WHITE,true,Paint.Align.CENTER,cw-12*dp);}}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){int c=cols(getWidth());float cw=(getWidth()-(c-1)*6*dp)/c;
                int i=(int)(e.getY()/(50*dp))*c+(int)(e.getX()/(cw+6*dp));if(i>=0&&i<names().length&&i!=value())pick(i);}
            return true;}
    }
    /** Picture tiles (the shapes, the cells): every tile drawn once into a bitmap, again only when what they show changes
     *  (as the dashboard's 모양 sheet: 19 windows each frame lagged). */
    private abstract class Pics extends Widget {
        final int n,minW,tileH;Bitmap bmp;int bmpKey;
        Pics(int n,int minW,int tileH){this.n=n;this.minW=minW;this.tileH=tileH;setLayoutParams(lp(-2));}
        abstract int sel();abstract String name(int i);abstract void pic(Canvas g,int i,float w,float h);abstract int key();abstract void tap(int i);
        boolean dim(){return false;}
        int state(){return (sel()*1000003+key())*2+(dim()?1:0);}
        int cols(int w){return Math.max(1,(int)(w/(minW*dp)));}
        @Override protected void onMeasure(int ws,int hs){int w=View.MeasureSpec.getSize(ws),c=cols(w),rows=(n+c-1)/c;setMeasuredDimension(w,Math.round(rows*(tileH+6)*dp));}
        @Override protected void onDraw(Canvas g){
            int w=getWidth(),h=getHeight(),key=state()*31+w+com.veloster.vehicle.Theme.current().id.hashCode()+com.veloster.i18n.UiText.language().hashCode();if(w<=0||h<=0)return;
            if(bmp==null||bmp.getWidth()!=w||bmp.getHeight()!=h){if(bmp!=null)bmp.recycle();bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);bmpKey=0;}
            if(bmpKey!=key||bmpKey==0){bmp.eraseColor(0);Canvas c=new Canvas(bmp);int cs=cols(w),s=sel();float cw=(w-(cs-1)*6*dp)/cs;
                for(int i=0;i<n;i++){float l=(i%cs)*(cw+6*dp),t=(i/cs)*(tileH+6)*dp;boolean on=i==s;box(c,l,t,l+cw,t+tileH*dp,on,false);
                    text(c,tr(name(i)),l+8*dp,t+17*dp,12,on?Sheet.BLUE:Sheet.MUTED,true,Paint.Align.LEFT,cw-14*dp);
                    c.save();c.translate(l+6*dp,t+22*dp);c.clipRect(0,0,cw-12*dp,(tileH-28)*dp);pic(c,i,cw-12*dp,(tileH-28)*dp);c.restore();}
                if(dim()){p.setStyle(Paint.Style.FILL);p.setColor(0xb0000000|col(0xff040506)&0xffffff);c.drawRect(0,0,w,h,p);}   // not in use now: seen, not picked
                bmpKey=key;}
            g.drawBitmap(bmp,0,0,null);}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){int cs=cols(getWidth());float cw=(getWidth()-(cs-1)*6*dp)/cs;
                int i=(int)(e.getY()/((tileH+6)*dp))*cs+(int)(e.getX()/(cw+6*dp));if(i>=0&&i<n&&!dim())tap(i);}
            return true;}
        @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();if(bmp!=null){bmp.recycle();bmp=null;}}
    }
    private LinearLayout.LayoutParams lp(int hdp){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,hdp<0?-2:px(hdp));l.bottomMargin=px(6);return l;}
}
