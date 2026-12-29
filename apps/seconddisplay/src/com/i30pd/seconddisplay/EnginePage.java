package com.i30pd.seconddisplay;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.veloster.vehicle.PhoneText;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.SoundPane;
import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SynthSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 설정 → 소리 → 엔진음 (owner 12-23, 안 가): one page for both engine sounds. 폰 소리 (kept on this phone at once) | 차 소리 (the
 *  draft, sent by [차에 적용]); 엔진 | 소리 조절 | 연결 or 재생 설정, as the car's pane (SoundPane); under them, always in view, what is
 *  chosen, 미리듣기, 끔/켬 and 크기. Choosing an engine changes its family too and never turns a sound on. All of it rows
 *  (SettingsScreen), so "rows" and "tap" reach everything. */
final class EnginePage {
    private final MainActivity a;
    /** 폰 소리 shown, else 차 소리. */
    boolean phone;
    private int tab,fam=SynthSet.A,fine;private boolean opened;
    EnginePage(MainActivity a){this.a=a;}
    private static String tr(String s){return PhoneText.tr(s);}
    SoundSheet sheet(){return phone?a.engineSet:a.sound;}
    /** The page on the sound in use and its engine. */
    void open(){opened=true;phone=a.phoneSound.on();tab=0;look();a.settings(SettingsScreen.ENGINE);}
    /** Shown without open() (a test's settings:9): 폰 | 차 settled before the page is built, since its bar is only the car's. */
    void ready(){if(!opened){opened=true;phone=a.phoneSound.on();look();}}
    private void look(){fine=0;fam=SynthSet.read(sheet().draftMap())[SynthSet.KIND.at];}
    private void stop(){a.engineSet.stop();a.sound.stop();}
    private void put(SoundSettings.Row r,int v){sheet().put(r,v);a.screen.refresh();}
    /** The chosen engine's name. */
    static String name(Map<String,Object> d){int[] v=SynthSet.read(d);if(v[SynthSet.KIND.at]!=SynthSet.OLD)return PhoneVoice.name(v);
        SoundSettings.Row r=SoundSettings.row("engine_sound_engine");int i=r.index(SoundSettings.get(d,r));return i<0?SettingsLayout.MYCAR_NAME:r.names[i];}
    /** The row that opens this page: whose sound, and its engine. */
    String summary(){boolean p=a.phoneSound.on();Map<String,Object> d=(p?a.engineSet:a.sound).draftMap();
        return tr(p?"폰":"차")+" · "+tr(!p&&SoundSettings.get(d,SoundSettings.row("engine_sound"))==0?"끔":a.sound.unknown()?"테스트 버전 소리":name(d));}
    /** The car's words beside the page's: what sounds now. */
    private String[] tags(){boolean p=a.phoneSound.on(),c=SoundSettings.get(a.sound.car(),SoundSettings.row("engine_sound"))!=0;
        return new String[]{!p?"끔":a.link!=null&&a.phoneSound.state().startsWith("재생 중")?"나는 중":"대기",!c?"끔":p?"쉼":"켬"};}

    void rows(List<String> it,List<Runnable> ac){
        final SoundSheet s=sheet();Map<String,Object> d=s.draftMap();final int[] v=SynthSet.read(d);final int kind=v[SynthSet.KIND.at];
        final SoundSettings.Row old=SoundSettings.row("engine_sound_engine");int en=SoundSettings.get(d,old);
        if(SettingsLayout.TRIAL_SOUNDS)add(it,ac,new Who(phone?0:1,tags(),new MainActivity.Pick(){public void picked(int i){stop();phone=i==0;look();a.screen.show(SettingsScreen.ENGINE);}}));
        add(it,ac,new Tabs(new String[]{"엔진","소리 조절",phone?"연결":"재생 설정"},tab,new MainActivity.Pick(){public void picked(int i){tab=i;a.screen.top();}}));
        if(!phone&&a.cfg.car.isEmpty()){it.add("ⓘ "+tr("차 값 받기 전 · 기본값 표시"));ac.add(null);}
        if(s.unknown()){it.add("ⓘ "+tr("차에서 테스트 버전 소리 사용 중 · 차에서 바꾸기"));ac.add(null);}
        if(tab==0){
            final int[] kinds=phone?new int[]{SynthSet.A,SynthSet.B}:s.synths()?SoundPane.kinds():new int[]{SynthSet.OLD};
            int at=0;for(int i=0;i<kinds.length;i++)if(kinds[i]==fam)at=i;fam=kinds[at];
            final SoundSettings.Row er=fam==SynthSet.OLD?old:SynthSet.engine(fam);
            if(kinds.length>1){String[] n=new String[kinds.length];final int[] cnt=new int[n.length];for(int i=0;i<n.length;i++){n[i]=SynthSet.KINDS[kinds[i]];cnt[i]=s.engines(kinds[i]);}
                add(it,ac,new Fams("소리 종류",n,cnt,at,new MainActivity.Pick(){public void picked(int i){fam=kinds[i];a.screen.top();}}));}
            String[] sub=new String[er.names.length];for(int i=0;i<sub.length;i++)sub[i]=fam!=SynthSet.OLD?SynthSet.about(fam,i):SettingsLayout.user(er.value(i))?"기여: 인치범":null;
            add(it,ac,new Tiles(Arrays.copyOf(er.names,s.engines(fam)),sub,fam==kind&&!s.unknown()?er.index(SoundSettings.get(d,er)):-1,new MainActivity.Pick(){public void picked(int i){
                s.put(er,er.value(i));if(fam!=kind)s.put(SynthSet.KIND,fam);a.screen.refresh();}}));   // the family and its engine at once; 끔 stays 끔
        }else if(tab==1)tune(it,ac,d,v,en);
        else if(phone)link(it,ac);else play(it,ac,d);
        final boolean carOnly=!phone&&kind==SynthSet.OLD&&(en>=SettingsLayout.SOUND_SYNTH&&!SettingsLayout.user(en)||old.index(en)<0);   // no recordings on the phone
        add(it,ac,new SettingsScreen.Card(SettingsScreen.FOOT){String key(){return "preview:"+phone+carOnly;}View view(Sheet look){return new PreviewBar(a,s,phone,carOnly);}});
        if(phone){
            add(it,ac,new SettingsScreen.Chips("폰 소리",new String[]{"끔","켬"},a.phoneSound.on()?1:0,false,new MainActivity.Pick(){public void picked(int i){
                if(i==1&&android.os.Build.VERSION.SDK_INT<PhoneSound.MIN_SDK){a.toast("Android 7 이상 필요");return;}
                a.prefs.edit().putBoolean("phone_sound",i==1).apply();a.phoneSound.sync();a.screen.refresh();}}).foot());
            add(it,ac,new Slide("소리 크기",a.phoneSound.volume(),5,100,5,40,false){String text(int x){return x+" %";}void set(int x){a.prefs.edit().putInt("phone_sound_vol",x).apply();}}.foot());
        }else{
            final SoundSettings.Row on=SoundSettings.row("engine_sound"),fl=SoundSettings.row("float_sound");Map<String,Object> c=s.car();
            int now=SoundSettings.get(d,on)==0?0:SoundSettings.get(d,fl)==0?1:2,was=SoundSettings.get(c,on)==0?0:SoundSettings.get(c,fl)==0?1:2;
            add(it,ac,new SettingsScreen.Chips("차 소리",SettingsLayout.TRI,now,now!=was,new MainActivity.Pick(){public void picked(int i){s.put(on,i>0?1:0);s.put(fl,i==2?1:0);a.screen.refresh();}}).foot());
            Slide vol=(Slide)slide(SoundSettings.row("engine_sound_volume"),d);vol.foot();add(it,ac,vol);
        }
    }
    private static void add(List<String> it,List<Runnable> ac,SettingsScreen.Card c){it.add(c.key());ac.add(c);}
    // ---- 소리 조절 ----
    private void tune(List<String> it,List<Runnable> ac,Map<String,Object> d,final int[] v,int en){
        final int kind=v[SynthSet.KIND.at];final List<SoundSettings.Row> main=new ArrayList<SoundSettings.Row>(),more=new ArrayList<SoundSettings.Row>();
        if(kind!=SynthSet.OLD){for(SoundSettings.Row r:SynthSet.main(v))main.add(r);for(SoundSettings.Row r:SynthSet.fine(v))more.add(r);
            if(phone){main.retainAll(PhoneVoice.only(SynthSet.main(v)));more.retainAll(PhoneVoice.only(SynthSet.fine(v)));}
            else for(SoundSettings.Row r:SynthSet.main(v))if(SynthSet.shift(r)&&!a.cfg.car.containsKey(r.key))main.remove(r);}   // a car app from before 변속음
        else{for(String k:new String[]{"engine_sound_exhaust","engine_sound_mix","engine_sound_pop","engine_sound_turbo","engine_sound_bov"})if(!SoundSettings.unused(k,en))main.add(SoundSettings.row(k));
            for(String k:new String[]{"engine_sound_hpf","engine_sound_pop_len","engine_sound_limiter","engine_sound_crack","engine_sound_bubble"})if(!SoundSettings.unused(k,en))more.add(SoundSettings.row(k));
            if(a.cfg.car.containsKey(SoundSettings.LAUNCH)&&!SoundSettings.unused(SoundSettings.LAUNCH,en))more.add(SoundSettings.row(SoundSettings.LAUNCH));
            if(!SoundSettings.unused("engine_sound_loud",en))more.add(SoundSettings.row("engine_sound_loud"));}
        if(main.isEmpty()){it.add("ⓘ "+tr("완성된 소리 · 스피커 설정만"));ac.add(null);for(SoundSettings.Row r:more)row(it,ac,r,d);return;}   // a recording, 차분한 순정+
        add(it,ac,new Fams("범위",SoundPane.FINE,null,fine,new MainActivity.Pick(){public void picked(int i){fine=i;a.screen.top();}}));
        for(SoundSettings.Row r:fine==0?main:more)row(it,ac,r,d);
        if(fine==0)return;
        it.add("기본값으로 — "+tr(kind==SynthSet.A?"이 엔진만":kind==SynthSet.B?"트랙 엔진 모두":SettingsLayout.SYNTHS?"기존 엔진 모두":"모든 엔진")+Sheet.OPENS);
        ac.add(new Runnable(){public void run(){final SoundSheet s=sheet();
            a.dlg(tr(kind==SynthSet.A?name(s.draftMap()):SettingsLayout.SYNTHS?SynthSet.KINDS[kind]:"엔진 사운드")+" · "+tr("기본값으로"))
                .setMessage(kind==SynthSet.A?phone?"이 엔진의 슬라이더 · 회전수":"이 엔진의 슬라이더 · 회전수 · 저음":kind==SynthSet.B?"트랙 엔진 공용 조절 값 · 이 엔진만의 조절 값":SettingsLayout.SYNTHS?"기존 엔진이 모두 같이 쓰는 조절 값":"모든 엔진이 같이 쓰는 조절 값")
                .setPositiveButton("기본값으로",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){
                    if(kind==SynthSet.OLD){for(SoundSettings.Row r:SoundSettings.ENGINE)if(SynthSet.oldOnly(r.key)&&!r.key.equals("engine_sound_engine"))s.put(r,r.def);}   // as the car's: also those this engine does not use
                    else for(SoundSettings.Row r:phone?PhoneVoice.resets(v):java.util.Arrays.asList(SynthSet.resets(v)))if(phone||!SynthSet.shift(r)||a.cfg.car.containsKey(r.key))s.put(r,phone?PhoneVoice.def(r):r.def);
                    a.screen.refresh();}})
                .setNegativeButton("취소",null).show();}});
    }
    /** A setting: chips, a switch, a slider, or a row that opens its list. */
    private void row(List<String> it,List<Runnable> ac,final SoundSettings.Row r,Map<String,Object> d){
        int v=SoundSettings.get(d,r);boolean lit=!phone&&v!=SoundSettings.get(sheet().car(),r);
        if(r.names!=null&&r.names.length<=5)add(it,ac,new SettingsScreen.Chips(r.name,r.names,r.kind==SoundSettings.BOOL?v:r.index(v),lit,new MainActivity.Pick(){public void picked(int i){put(r,r.value(i));}}));
        else if(r.kind==SoundSettings.BOOL){it.add((lit?"▶ ":"")+r.name+" — "+(v!=0?"켬":"끔"));ac.add(new Runnable(){public void run(){put(r,SoundSettings.get(sheet().draftMap(),r)!=0?0:1);}});}
        else if(r.key.equals("engine_sound_route")){it.add((lit?"▶ ":"")+r.name+" — "+SoundSheet.value(r,v)+Sheet.OPENS);ac.add(new Runnable(){public void run(){a.sound.edit(r);}});}
        else add(it,ac,slide(r,d));
    }
    private Slide slide(final SoundSettings.Row r,Map<String,Object> d){
        int v=SoundSettings.get(d,r);final int[] all=SynthSet.read(d);final boolean steps=r.kind==SoundSettings.CHOICE;   // 저음: its steps, a Hz between two of them at the nearest
        int def=phone?PhoneVoice.def(r):r.def,x=v,lo=r.min,hi=r.max;if(steps){def=r.index(r.def);x=SettingsLayout.bassIndex(v);lo=0;hi=r.names.length-1;}
        return new Slide(r.name,x,lo,hi,r.step,def,!phone&&v!=SoundSettings.get(sheet().car(),r)){
            String text(int y){return r.at>=0?SynthSet.shownText(r,y,all):tr(SoundSheet.value(r,steps?r.value(y):y));}
            void set(int y){sheet().put(r,steps?r.value(y):y);}};}
    // ---- 재생 설정 (차), 연결 (폰) ----
    private void play(List<String> it,List<Runnable> ac,Map<String,Object> d){
        for(String k:new String[]{"engine_sound_place","engine_sound_yield","engine_sound_boost","engine_sound_fast","engine_sound_lead_ms","engine_sound_route"})row(it,ac,SoundSettings.row(k),d);
        if(!SettingsLayout.TRIAL_SOUNDS)return;
        if(PackOut.ENGINE.carHas<0)PackOut.ENGINE.ask(a);   // 녹음 엔진음 음원팩 (from upstream 1fbe28d3): fetched here, sent to the car
        it.add("녹음 음원팩 — "+PackOut.ENGINE.state(a)+Sheet.OPENS);ac.add(new Runnable(){public void run(){PackOut.ENGINE.tap(a);}});
    }
    private void link(List<String> it,List<Runnable> ac){
        final PhoneSound p=a.phoneSound;
        it.add("상태 — "+(p.on()?p.state():"꺼짐"));ac.add(null);   // not 끔: that word draws a switch, and this row is none
        it.add("지연 재기 — "+(p.measuring()?tr("재는 중"):p.lag()>0?p.lag()+" ms":"—")+Sheet.OPENS);ac.add(new Runnable(){public void run(){
            if(!p.on()){a.toast("폰 소리 켜고 다시");return;}
            if(a.driving()){a.toast("정차 중에만");return;}
            a.dlg("지연 재기").setMessage("차 스피커에서 짧은 소리 5번 · 음악 끄고 약 10초")
                .setPositiveButton("시작",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){
                    if(android.os.Build.VERSION.SDK_INT>=23&&!a.granted("android.permission.RECORD_AUDIO"))a.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},MainActivity.REQ_MIC);else p.measure();}})
                .setNegativeButton("닫기",null).show();}});
    }

    // ---- the page's own rows ----
    private static TextView one(Sheet look,String s,float sp,int c,boolean b){TextView t=look.label(s,sp,c,b);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;}
    private static LinearLayout line(Sheet look){LinearLayout l=new LinearLayout(look.activity());l.setBaselineAligned(false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=look.px(8);l.setLayoutParams(p);return l;}
    private static void face(Sheet look,View v,boolean on){v.setBackgroundDrawable(Sheet.press(look.new Box(Sheet.col(on?Sheet.PANEL_ON:Sheet.PANEL),on?Sheet.col(Sheet.BLUE):0,false,on),look.new Box(Sheet.col(Sheet.PANEL_ON),Sheet.col(Sheet.BLUE),false,false)));}
    /** 폰 소리 | 차 소리, each with what it does now. */
    private static final class Who extends SettingsScreen.Chips {
        final String[] tag;
        Who(int sel,String[] tag,MainActivity.Pick p){super("누구 소리",new String[]{"폰 소리","차 소리"},sel,false,p);this.tag=tag;zone=SettingsScreen.HEAD;}
        private static final int GAP=6;
        private boolean live(int i){return tag[i].equals("나는 중")||tag[i].equals("켬");}
        private static int wide(View v){v.measure(0,0);return v.getMeasuredWidth();}
        private TextView tag(Sheet look,int i){boolean live=live(i);TextView t=one(look,tag[i],10,live?Sheet.DARK_INK:Sheet.MUTED,true);t.setPadding(look.px(7),look.px(3),look.px(7),look.px(3));
            t.setBackgroundDrawable(look.new Box(live?Sheet.col(Sheet.BLUE):com.veloster.vehicle.Look.S3,0,false,false));return t;}
        @Override String key(){return super.key()+tag[0]+tag[1];}
        @Override View view(Sheet look){LinearLayout l=line(look);android.util.DisplayMetrics m=look.activity().getResources().getDisplayMetrics();boolean under=m.widthPixels>m.heightPixels;   // the word under the name: landscape (a narrow column), or a name and word that would touch
            for(int i=0;i<2;i++)under|=wide(tag(look,i))+wide(one(look,names[i],14,Sheet.WHITE,true))+look.px(GAP)>(m.widthPixels-look.px(28+8))/2-look.px(12+10);
            for(int i=0;i<2;i++){final int k=i;boolean on=i==sel,live=live(i);LinearLayout c=new LinearLayout(look.activity());c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER_VERTICAL);c.setPadding(look.px(12),look.px(8),look.px(10),look.px(8));
                LinearLayout h=new LinearLayout(look.activity());h.setGravity(Gravity.CENTER_VERTICAL);h.addView(one(look,names[i],14,Sheet.WHITE,on),new LinearLayout.LayoutParams(0,-2,1));
                if(!under){LinearLayout.LayoutParams g=new LinearLayout.LayoutParams(-2,-2);g.leftMargin=look.px(GAP);h.addView(tag(look,i),g);}c.addView(h);
                TextView s=one(look,under?tag[i]:i==0?"블루투스로 차에서":"차 앱이 직접",12,under&&live?Sheet.BLUE:Sheet.MUTED,false);s.setPadding(0,look.px(3),0,0);c.addView(s);face(look,c,on);
                if(!on)c.setOnClickListener(new View.OnClickListener(){public void onClick(View x){pick.picked(k);}});
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,look.px(60),1);if(i>0)p.leftMargin=look.px(8);l.addView(c,p);}
            return l;}
    }
    private static final class Tabs extends SettingsScreen.Chips {
        Tabs(String[] n,int sel,MainActivity.Pick p){super("탭",n,sel,false,p);zone=SettingsScreen.TABS;}
        @Override View view(Sheet look){LinearLayout l=line(look);
            for(int i=0;i<names.length;i++){final int k=i;boolean on=i==sel;TextView c=one(look,names[i],15,on?Sheet.WHITE:Sheet.MUTED,on);c.setGravity(Gravity.CENTER);face(look,c,on);
                if(!on)c.setOnClickListener(new View.OnClickListener(){public void onClick(View x){pick.picked(k);}});
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,look.px(44),1);if(i>0)p.leftMargin=look.px(6);l.addView(c,p);}
            return l;}
    }
    /** A look only (which engines, which sliders): lit, not filled, so it does not read as a setting. */
    private static final class Fams extends SettingsScreen.Chips {
        final int[] count;
        Fams(String name,String[] n,int[] count,int sel,MainActivity.Pick p){super(name,n,sel,false,p);this.count=count;}
        @Override View view(Sheet look){LinearLayout l=line(look);
            for(int i=0;i<names.length;i++){final int k=i;boolean on=i==sel;TextView c=one(look,names[i],14,on?Sheet.BLUE:Sheet.MUTED,on);if(count!=null)c.append("  "+count[i]);c.setGravity(Gravity.CENTER);
                c.setBackgroundDrawable(look.new Box(Sheet.col(on?Sheet.PANEL_ON:Sheet.PANEL),0,false,false));if(!on)c.setOnClickListener(new View.OnClickListener(){public void onClick(View x){pick.picked(k);}});
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,look.px(40),1);if(i>0)p.leftMargin=look.px(6);l.addView(c,p);}
            return l;}
    }
    /** The engines: two in a row, three in landscape. */
    private static final class Tiles extends SettingsScreen.Chips {
        final String[] sub;
        Tiles(String[] n,String[] sub,int sel,MainActivity.Pick p){super("엔진",n,sel,false,p);this.sub=sub;}
        @Override View view(Sheet look){Activity a=look.activity();android.util.DisplayMetrics m=a.getResources().getDisplayMetrics();int cols=m.widthPixels>m.heightPixels?3:2;
            LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);
            for(int r=0;r*cols<names.length;r++){LinearLayout l=line(look);((LinearLayout.LayoutParams)l.getLayoutParams()).bottomMargin=look.px(6);
                for(int j=0;j<cols;j++){final int k=r*cols+j;LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(j>0)p.leftMargin=look.px(6);
                    if(k>=names.length){l.addView(new View(a),p);continue;}boolean on=k==sel;
                    LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER_VERTICAL);c.setPadding(look.px(12),look.px(6),look.px(8),look.px(6));c.setMinimumHeight(look.px(sub[Math.min(r*cols+cols,names.length)-1]==null?46:54));c.addView(new Name(look,names[k],on));
                    if(sub[k]!=null){TextView s=one(look,sub[k],12,on?Sheet.WHITE:Sheet.MUTED,false);s.setPadding(0,look.px(2),0,0);c.addView(s);}face(look,c,on);
                    if(!on)c.setOnClickListener(new View.OnClickListener(){public void onClick(View x){pick.picked(k);}});l.addView(c,p);}
                v.addView(l);}
            return v;}
    }
    /** An engine's name, whole: too long for its tile (사용자 기여, two in a row) = two lines, broken at its " · ". */
    private static final class Name extends TextView {
        private final String name;
        Name(Sheet look,String n,boolean on){super(look.activity());TextView t=look.label(n,15,on?Sheet.BLUE:Sheet.WHITE,on);name=t.getText().toString();
            setText(name);setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,t.getTextSize());setTextColor(t.getTextColors());setTypeface(t.getTypeface());setIncludeFontPadding(false);}
        @Override protected void onMeasure(int w,int h){
            String s=MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED&&getPaint().measureText(name)>MeasureSpec.getSize(w)?name.replace(" · "," ·\n"):name;
            if(!s.contentEquals(getText()))setText(s);super.onMeasure(w,h);}
    }
    /** A slider in its row: moved and heard at once (set), the page drawn again when the finger lifts. */
    abstract class Slide extends SettingsScreen.Card {
        final String name;final int v,min,max,step,def;final boolean lit;
        Slide(String name,int v,int min,int max,int step,int def,boolean lit){this.name=name;this.v=v;this.min=min;this.max=max;this.step=step;this.def=def;this.lit=lit;}
        Slide foot(){zone=SettingsScreen.SIDE;return this;}
        abstract String text(int x);
        abstract void set(int x);
        @Override String key(){return "slide:"+name+": "+text(v)+(lit?"*":"");}
        @Override String row(){return name+": "+text(v);}
        @Override boolean tap(String s){int x;try{x=Integer.parseInt(s);}catch(NumberFormatException e){return false;}set(Math.max(min,Math.min(max,min+Math.round((x-min)/(float)step)*step)));return true;}
        @Override View view(Sheet look){final boolean foot=zone==SettingsScreen.SIDE;
            LinearLayout b=new LinearLayout(a);b.setOrientation(LinearLayout.VERTICAL);b.setPadding(look.px(foot?0:6),look.px(foot?0:8),look.px(foot?0:6),look.px(foot?0:2));if(!foot)b.setBackgroundDrawable(look.new Box(Sheet.col(Sheet.PANEL),0,false,false));
            LinearLayout h=new LinearLayout(a);h.setPadding(look.px(8),0,look.px(8),0);h.addView(one(look,name,foot?13:15,lit?Sheet.BLUE:foot?Sheet.MUTED:Sheet.WHITE,false),new LinearLayout.LayoutParams(0,-2,1));
            final TextView t=one(look,"",foot?13:15,Sheet.BLUE,false);t.setText(text(v));h.addView(t);b.addView(h);
            SeekBar s=new SeekBar(a){final Paint p=new Paint();   // the default's place, a thin mark under the track
                @Override protected synchronized void onDraw(Canvas c){float x=getPaddingLeft()+(getWidth()-getPaddingLeft()-getPaddingRight())*(def-min)/(float)(max-min),d=getResources().getDisplayMetrics().density,y=getHeight()/2f;p.setColor(Sheet.col(Sheet.MUTED));c.drawRect(x-d,y+5*d,x+d,y+11*d,p);super.onDraw(c);}};
            s.setMax((max-min)/step);s.setProgress((v-min)/step);look.style(s);s.setPadding(look.px(14),0,look.px(14),0);s.setContentDescription(tr(name));b.addView(s,new LinearLayout.LayoutParams(-1,look.px(32)));
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int p,boolean u){if(!u)return;int x=min+p*step;t.setText(text(x));set(x);}
                public void onStartTrackingTouch(SeekBar b){a.screen.sliding=true;}
                public void onStopTrackingTouch(SeekBar b){a.screen.sliding=false;a.screen.refresh();}});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=look.px(6);b.setLayoutParams(p);return b;}
    }
}
