package com.i30pd.seconddisplay;

import android.content.DialogInterface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.veloster.vehicle.FloatPanel;
import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.PhoneEngine;
import com.veloster.vehicle.ShiftGuide;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.SoundSettings;
import com.veloster.vehicle.SynthSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 소리 설정 (menu → 차 → 소리): the car's engine sound and 효과음 settings (SoundSettings: the dashboard's keys and ranges),
 * changed here as a draft, heard on the phone (미리듣기: PhoneEngine, the car's chosen synthesizer or old sound, driven by SoundPreview's pedal, brake and
 * gear), then sent as RemoteEdits (the car applies them at 0 km/h). 차에서 듣기 is not here yet: phone only.
 * floating: the same draft for 플로팅 설정 (FloatSettings), shown by FloatPane (the window drawn with the draft over its
 * controls); the window off and 내 앱's button hidden together is refused here (the owner's rule).
 */
final class SoundSheet implements ApplyBar.Src {
    private final MainActivity a;
    /** The phone's changes only (Draft), over the car's values; kept in the preferences (a change made without the car stays). */
    private Draft dr;
    private final boolean floating;
    /** 폰 엔진음 (owner 12-23): the same rows and sliders for the phone's own engine: kept here at once, never sent. */
    private final boolean phone;
    /** draftMap() as last built: again when the phone's changes or the car's values change (carChanged). */
    private Map<String,Object> view;
    SoundSheet(MainActivity a,boolean floating){this(a,floating,false);}
    /** The phone's own engine. */
    SoundSheet(MainActivity a){this(a,false,true);}
    private SoundSheet(MainActivity a,boolean floating,boolean phone){this.a=a;this.floating=floating;this.phone=phone;}
    /** What the changes lie over: the car's values, the phone's own engine at first. */
    private Map<String,Object> base(){return phone?PhoneVoice.BASE:a.cfg.car;}
    private static String tr(String s){return com.veloster.vehicle.PhoneText.tr(s);}

    private String prefKey(){return phone?"phone_engine":floating?"draft_float":"draft_sound";}
    private Draft dr(){if(dr==null){dr=new Draft(all().toArray(new SoundSettings.Row[0]),floating);dr.load(a.prefs.getString(prefKey(),null));}return dr;}
    private void saveDraft(){view=null;a.prefs.edit().putString(prefKey(),dr().save()).apply();if(demoing()!=0)playing=new TreeMap<String,Object>(draft());}   // a demo goes on with it
    /** The car's values came (a cfg line): what it has now shows, a change it took goes. */
    void carChanged(){view=null;if(dr!=null&&dr.prune(a.cfg.car))saveDraft();
        if(!phone&&!floating&&synths()&&synth(draft())[SynthSet.ENGINE_B.at]>=engines(SynthSet.B)&&dr().drop(SynthSet.ENGINE_B.key,SynthSet.KIND.key))saveDraft();   // picked for a newer car
        {SoundSettings.Row e=SoundSettings.row("engine_sound_engine");if(!phone&&!floating&&!a.cfg.car.isEmpty()&&e.index(SoundSettings.get(draft(),e))>=engines(SynthSet.OLD)&&dr().drop(e.key,SynthSet.KIND.key))saveDraft();}
        st.carCame(a.edits);}
    /** The car's values for every row (플로팅: 모양 끔 shows 버튼 숨김 끔, the dashboard's keepWayBack). */
    Map<String,Object> car(){return dr().car(base());}
    Map<String,Object> draftMap(){if(view==null)view=dr().view(base());return view;}
    private Map<String,Object> draft(){return draftMap();}
    private List<SoundSettings.Row> all(){List<SoundSettings.Row> l=new ArrayList<SoundSettings.Row>();
        if(phone)return java.util.Arrays.asList(PhoneVoice.ROWS);
        if(floating){for(SoundSettings.Row r:FloatSettings.ROWS)l.add(r);return l;}
        for(SoundSettings.Row r:SoundSettings.ENGINE)l.add(r);for(SoundSettings.Row r:SoundSettings.FX)l.add(r);if(SettingsLayout.SYNTHS)for(SoundSettings.Row r:SynthSet.ROWS)l.add(r);return l;}
    /** The car has the two synthesizers (it always sends 소리 종류 then): an older car shows only the old sounds, as before. */
    boolean synths(){return SettingsLayout.SYNTHS&&a.cfg.car.containsKey(SynthSet.KIND.key);}
    /** How many of kind's engines can be picked here: the phone's own all, the car's what it said it has (an older car refuses the
     *  newer number but would take 소리 종류 sent with it, and play another engine). */
    int engines(int kind){
        if(kind==SynthSet.OLD)return SoundSettings.row("engine_sound_engine").names.length-(a.cfg.car.isEmpty()||!SettingsLayout.TRIAL_SOUNDS?0:SettingsLayout.USER_NAMES.length-SoundSettings.users(a.cfg.car));   // the 사용자 기여 ones last: not for an older car
        int n=SynthSet.engine(kind).names.length;if(phone||kind==SynthSet.A)return n;
        Object c=a.cfg.car.get(SynthSet.COUNT);return Math.min(n,c instanceof Number?((Number)c).intValue():9);}
    /** The car (a test build) plays a sound this phone app does not have: said, never changed from here. */
    boolean unknown(){return !phone&&!(SettingsLayout.TRIAL_SOUNDS&&SettingsLayout.SYNTHS)&&SoundSettings.beyond(a.cfg.car);}
    private int[] synth(Map<String,Object> d){return SynthSet.read(d);}
    /** Rows the phone changed and the car does not have yet. */
    List<SoundSettings.Row> changed(){Draft d=dr();boolean was=!d.isEmpty();List<SoundSettings.Row> l=d.changed(a.cfg.car);if(was&&d.isEmpty())saveDraft();return l;}
    static String value(SoundSettings.Row r,int v){
        if(r.kind==SoundSettings.BOOL)return v!=0?"켬":"끔";
        if(r.kind==SoundSettings.CHOICE){int i=r.index(v);return i>=0?r.names[i]:r.key.equals("engine_sound_hpf")?v+" Hz":"—";}
        if(r.key.equals("speed_chime_kmh")&&v<=0)return "끔";
        if(r.unit.equals("ms")&&v==0)return "끔";
        if(r.key.equals(ShiftGuide.BEEP_KEY)&&v<=0)return "변속 목표와 같게";
        return v+" "+r.unit;
    }

    /** Its group on the screen, or its changed rows again (SettingsScreen). */
    void open(){a.settings(phone?SettingsScreen.ENGINE:floating?SettingsScreen.FLOAT:a.screen!=null&&a.screen.at(SettingsScreen.ENGINE)?SettingsScreen.ENGINE:SettingsScreen.SOUND);}
    /** 소리: 엔진음 (EnginePage) and 차 효과음; 차에 적용 is the bar under them (ApplyBar). */
    void rows(List<String> items,List<Runnable> acts){
        Map<String,Object> d=draft();
        if(a.cfg.car.isEmpty()){items.add("ⓘ "+tr("차 값 받기 전 · 기본값 표시"));acts.add(null);}
        items.add("엔진음 — "+a.engine.summary()+Sheet.OPENS);acts.add(new Runnable(){public void run(){a.engine.open();}});
        items.add("## 차 효과음");acts.add(null);
        for(SoundSettings.Row r:SoundSettings.FX)if(!r.key.equals(ShiftGuide.BEEP_KEY)||a.cfg.car.containsKey(r.key))row(items,acts,r,d);   // an older car has no 변속 알림음 RPM
    }
    /** "미드십 V8 · 로드": what 미리듣기 plays. */
    String chosen(){Map<String,Object> d=draft();if(!SettingsLayout.SYNTHS)return tr(EnginePage.name(d));return tr(EnginePage.name(d))+" · "+tr(SynthSet.KINDS[synth(d)[SynthSet.KIND.at]]);}
    boolean previewing(){return player!=null;}
    /** 미리듣기 off. */
    void stop(){player=null;demo=0;}
    // ---- the [차에 적용] bar (ApplyBar) ----
    private final ApplyState st=new ApplyState();
    /** The bar's state now (also on every car answer: the time it finished is right even when the screen is shut). */
    public ApplyState state(){
        Map<String,String> ch=new TreeMap<String,String>(),names=new TreeMap<String,String>();List<String> keys=new ArrayList<String>();Map<String,Object> d=draft();
        for(SoundSettings.Row r:all()){keys.add(r.key);names.put(r.key,tr(r.name));}
        for(SoundSettings.Row r:changed())ch.put(r.key,ApplyState.json(SoundSettings.box(r,SoundSettings.get(d,r))));
        st.update(ch,names,keys,a.edits,a.link!=null,System.currentTimeMillis());return st;
    }
    public void apply(){if(a.link!=null)send();open();}
    public void revert(){dr().clear();saveDraft();open();}
    private void row(List<String> items,List<Runnable> acts,final SoundSettings.Row r,Map<String,Object> d){
        int v=SoundSettings.get(d,r);boolean ch=!phone&&v!=SoundSettings.get(car(),r);
        if(r.kind==SoundSettings.CHOICE&&r.names.length<=5){   // a few choices: chips (점검 5단계, P6)
            SettingsScreen.Chips c=new SettingsScreen.Chips(r.name,r.names,r.index(v),ch,new MainActivity.Pick(){public void picked(int i){put(r,r.value(i));open();}});
            items.add(c.key());acts.add(c);return;}
        items.add((ch?"▶ ":"")+r.name+" — "+value(r,v)+(r.kind==SoundSettings.BOOL?"":Sheet.OPENS));   // ›: a list opens (a switch does not)   // ▶: changed, not sent (the row lit); Sheet translates each side
        acts.add(new Runnable(){public void run(){edit(r);}});
    }
    void edit(final SoundSettings.Row r){
        final Map<String,Object> d=draft();int v=SoundSettings.get(d,r);
        if(r.kind==SoundSettings.BOOL){put(r,v!=0?0:1);open();return;}
        final List<Integer> vals=new ArrayList<Integer>();
        if(r.kind==SoundSettings.CHOICE)for(int i=0;i<r.names.length;i++)vals.add(r.value(i));
        else{if(r.key.equals("speed_chime_kmh")){vals.add(0);for(int k=com.veloster.vehicle.SpeedChime.MIN;k<=r.max;k+=r.step)vals.add(k);}
            else if(r.key.equals(ShiftGuide.BEEP_KEY)){vals.add(0);com.veloster.vehicle.VehicleProfile p=a.remote.model.profile();for(int k=p.shiftMin;k<=p.shiftTop();k+=r.step)vals.add(k);}   // the car's own range
            else for(int k=r.min;k<=r.max;k+=r.step)vals.add(k);}
        String[] names=new String[vals.size()];
        for(int i=0;i<names.length;i++)names[i]=(vals.get(i)==v?"▶ ":"")+tr(value(r,vals.get(i)))+(r.kind==SoundSettings.RANGE&&vals.get(i)==r.def?" · "+tr("기본"):"");
        a.choose(r.name,names,new MainActivity.Pick(){public void picked(int i){put(r,vals.get(i));open();}});
    }
    /** A draft value; 플로팅: never the window off with 내 앱's button hidden (put back, said why). */
    void put(SoundSettings.Row r,int v){
        boolean ok=dr().put(base(),r,v);saveDraft();if(phone)a.phoneSound.settings();
        if(!ok)a.toast("플로팅 끔 + 버튼 숨김은 안 됨 · 하나는 켜 두기");
    }
    /** The changed rows as edits (each its own, as the 차 설정 rows); the car takes them at 0 km/h. The bar shows where they are. */
    private void send(){
        long at=System.currentTimeMillis();Map<String,String> kv=new TreeMap<String,String>();List<String> un=new ArrayList<String>(state().unsent);
        for(SoundSettings.Row r:changed()){if(!un.contains(r.key))continue;   // already on its way: not again (its step stays)
            Object v=SoundSettings.box(r,SoundSettings.get(draft(),r));
            a.edits.setting(r.key,v,at,tr(r.name));kv.put(r.key,ApplyState.json(v));}
        st.sent(kv);a.saveEdits();if(a.link!=null)a.sendEdits();
    }
    // ---- 플로팅 미리보기 ----
    /** The draft onto FloatPanel's switches (the phone has no floating window of its own: nothing else reads them here). */
    static void onPanel(Map<String,Object> d){
        int shape=SoundSettings.get(d,FloatSettings.row("float_shape"));
        FloatPanel.shape=shape;FloatPanel.lastShape=shape==FloatPanel.OFF?FloatPanel.CARD:shape;
        FloatPanel.size=SoundSettings.get(d,FloatSettings.row("float_size"));FloatPanel.scale=FloatPanel.cleanScale(SoundSettings.get(d,FloatSettings.row("float_scale")));FloatPanel.alpha=SoundSettings.get(d,FloatSettings.row("float_alpha"));
        FloatPanel.skin=SoundSettings.get(d,FloatSettings.row("float_skin"));FloatPanel.dn=SoundSettings.get(d,FloatSettings.row("float_dn"));
        FloatPanel.skinDay=SoundSettings.get(d,FloatSettings.row("float_skin_day"));FloatPanel.skinNight=SoundSettings.get(d,FloatSettings.row("float_skin_night"));
        FloatPanel.musicStrip=SoundSettings.get(d,FloatSettings.row("float_music_strip"))!=0;FloatPanel.camSlot=SoundSettings.get(d,FloatSettings.row("float_cam_slot"));FloatPanel.lyricBar=FloatPanel.cleanLyricBar(SoundSettings.get(d,FloatSettings.row("float_lyric_bar")));FloatPanel.lyricSize=SoundSettings.get(d,FloatSettings.row("float_lyric_size"));
        SoundSettings.Row pw=FloatSettings.row("float_power_strip");FloatPanel.powerStrip=pw!=null&&SoundSettings.get(d,pw)!=0;
        for(int k=0;k<FloatSettings.MAX_CELLS;k++){FloatPanel.cells[k]=SoundSettings.get(d,FloatSettings.row("float_cell_"+k));FloatPanel.graphs[k]=SoundSettings.get(d,FloatSettings.row("float_graph_"+k));}
        int ef=FloatPanel.lastShape;FloatPanel.count=FloatPanel.fitCount(ef,SoundSettings.get(d,FloatSettings.row("float_count")));
    }
    // ---- 미리듣기 ----
    private volatile Thread player;
    private final SoundPreview pv=new SoundPreview();
    private volatile Map<String,Object> playing;
    /** 시연 주행: the synthesizer's page's own demo (lap.c), the same rpm as heard there; 내 차 주행: a minute of 데모 주행. */
    static final int LAP=1,CAR=2;
    private volatile int demo;
    /** What a demo sounds at: rpm, throttle, brake, gear, km/h. */
    final double[] now=new double[5];
    int demoing(){return player!=null?demo:0;}
    /** Starts one, or stops it when it plays; it goes on and on until then, or until this page is left. */
    void demo(final int m){
        boolean stop=demoing()==m;player=null;demo=0;if(stop)return;
        if(m==LAP&&!PhoneEngine.can()){a.toast("이 폰은 합성기 안 됨");return;}
        playing=new TreeMap<String,Object>(draft());final double red=redline();java.util.Arrays.fill(now,0);
        final Thread t=new Thread("sound-demo"){public void run(){final Thread me=this;final DemoDrive d=new DemoDrive();
            new EnginePlay(){
                private PhoneEngine was;
                boolean on(){return player==me&&a.front;}
                Map<String,Object> voice(){return playing;}
                float level(){return loud();}
                void render(PhoneEngine en,Map<String,Object> v,short[] pcm){en.preview=true;
                    if(m==LAP){if(en!=was){en.lap(was==null?1:2);was=en;}
                        en.render(v,Double.NaN,0,Double.NaN,0,0,red,true,pcm);if(player==me)en.lapNow(now);return;}
                    d.lap(en.block/(double)en.rate);double[] n=d.now();double rpm=SoundPreview.IDLE+(n[0]-SoundPreview.IDLE)*(red-SoundPreview.IDLE)/(6500-SoundPreview.IDLE);   // the demo's car has 6500
                    en.render(v,rpm,d.pedal(),n[1],d.kmh(),d.gear(),red,true,pcm);
                    if(player==me){now[0]=rpm;now[1]=d.pedal();now[2]=Math.min(1,d.brake());now[3]=d.gear();now[4]=d.kmh();}}
            }.run(a);if(player==me)player=null;}};
        demo=m;player=t;t.start();a.ui.postDelayed(new Runnable(){public void run(){if(player!=t)return;
            if(a.screen==null||!a.screen.at(SettingsScreen.ENGINE)||a.engine.phone!=phone){player=null;return;}a.ui.postDelayed(this,150);}},150);
    }
    /** 폰 소리: its 크기, as on the road (PhoneSound); the car's has its own (PhoneEngine.preview). */
    private float loud(){return phone?a.phoneSound.volume()/100f:1;}
    private double redline(){Object rl=a.cfg.car.get("redline");return rl instanceof Number&&((Number)rl).intValue()>0?((Number)rl).intValue():6500;}
    void preview(){
        player=null;demo=0;
        final float dp=a.getResources().getDisplayMetrics().density;
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        final TextView read=new TextView(a);read.setTextSize(18);read.setSingleLine(true);read.setGravity(Gravity.CENTER);read.setPadding(0,0,0,(int)(10*dp));read.setText(" ");box.addView(read);
        final TextView pl=new TextView(a);pl.setText(tr("가속 페달")+" 0 %");box.addView(pl);
        SeekBar acc=new SeekBar(a);acc.setMax(100);box.addView(acc);
        acc.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean u){pv.pedal=p;pl.setText(tr("가속 페달")+" "+p+" %");}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        final CheckBox brk=new CheckBox(a);brk.setText(tr("브레이크 (누르고 있기)"));
        brk.setOnTouchListener(new View.OnTouchListener(){public boolean onTouch(View v,MotionEvent e){
            int x=e.getActionMasked();boolean on=x==MotionEvent.ACTION_DOWN||x==MotionEvent.ACTION_MOVE;pv.brake=on;brk.setChecked(on);return true;}});
        LinearLayout.LayoutParams bl=new LinearLayout.LayoutParams(-1,-2);bl.topMargin=(int)(10*dp);box.addView(brk,bl);
        LinearLayout gears=new LinearLayout(a);gears.setOrientation(LinearLayout.HORIZONTAL);
        final CheckBox[] g=new CheckBox[7];
        for(int i=0;i<7;i++){final int k=i;g[i]=new CheckBox(a);g[i].setText(i==0?"N":String.valueOf(i));g[i].setGravity(Gravity.CENTER);g[i].setChecked(i==pv.gear);
            g[i].setOnClickListener(new View.OnClickListener(){public void onClick(View v){pv.gear=k;for(int j=0;j<7;j++)g[j].setChecked(j==k);}});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=i<6?(int)(4*dp):0;gears.addView(g[i],lp);}
        LinearLayout.LayoutParams gl=new LinearLayout.LayoutParams(-1,-2);gl.topMargin=(int)(10*dp);box.addView(gears,gl);
        final TextView note=new TextView(a);note.setTextSize(13);note.setText(tr((synth(draft())[SynthSet.KIND.at]!=SynthSet.OLD?!PhoneEngine.can():SoundSettings.get(draft(),SoundSettings.row("engine_sound_engine"))>=com.veloster.vehicle.SettingsLayout.SOUND_SYNTH&&!SettingsLayout.user(SoundSettings.get(draft(),SoundSettings.row("engine_sound_engine"))))?"이 엔진은 차에서만 · 폰은 기본 소리":"바꾼 값으로 폰에서 재생"));note.setPadding(0,(int)(10*dp),0,0);box.addView(note);
        playing=new TreeMap<String,Object>(draft());
        pv.redline=redline();
        final android.app.Dialog dl=a.dlg("미리듣기").setView(box).setNegativeButton("닫기",new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){open();}}).show();
        dl.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface x){player=null;}});
        start();
        read.post(new Runnable(){public void run(){if(!dl.isShowing())return;if(!a.front){dl.dismiss();return;}   // the screen off or another app: silent, and no dialog left without its sound
            read.setText(String.format(Locale.US,"%s · %.0f rpm · %.0f km/h · %+.2f bar",pv.gear==0?"N":String.valueOf(pv.gear),pv.rpm,pv.kmh,pv.boost));read.postDelayed(this,100);}});
    }
    private void start(){
        final Thread t=new Thread("sound-preview"){public void run(){play(this);}};player=t;pv.rpm=SoundPreview.IDLE;pv.kmh=0;pv.pedal=0;pv.brake=false;t.start();
    }
    private void play(final Thread me){
        final Map<String,Object> set=playing;
        new EnginePlay(){
            boolean on(){return player==me&&a.front;}
            Map<String,Object> voice(){return set;}
            float level(){return loud();}
            void render(PhoneEngine en,Map<String,Object> v,short[] pcm){en.preview=true;pv.step(en.block/(double)en.rate);en.render(v,pv.rpm,pv.synthPedal(),pv.boost,pv.kmh,pv.synthGear(),pv.redline,true,pcm);}
        }.run(a);
    }
}
