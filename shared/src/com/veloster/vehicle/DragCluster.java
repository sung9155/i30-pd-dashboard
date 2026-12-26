package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.Locale;

/**
 * 드래그 (from upstream af19dfe3 · 7839d225 · d937f2e4 · 9099106e): the start tree lights in turn on entry (a silent lamp test),
 * a safety notice before each arm, start tones in step with the lamps (ShiftBeep.playDrag, 효과음 음량; the speaker beside
 * DRAG or 설정 → 알림음 turns them off), shift lights from our shift target (the race tab's cue), and the first 12 s of the
 * run as speed · RPM with each gear change and its time (DragTrace; 7DCT its gear, 6MT the calculated gear timed at the
 * clutch release; nothing without a gear signal). No track photo (upstream's strip.jpg has no stated source): the tree is drawn.
 * Each run requires confirmation of the safety notice.
 * Once armed, 1.5 s stopped on the brake with the accelerator at rest stages the tree, three ambers count down, green waits
 * up to 10 s for the launch. The launch is the accelerator's packet after the brake is let go (upstream 85e7f167: speed
 * never starts it; letting the brake go onto a held throttle does not either): reaction from green (before green lights
 * red), 0-60, 0-100 km/h, 201 m (1/8 mile) and the speed there. Since 12-18 (owner: one calculation) the screen does not time them: it
 * shows DriveStats' launch (launchAt · launch60 · launch100 · eighthS · eighthTrap, timed between samples on the engine's
 * tick), the same numbers as the 기록 screen and 기록실 (0-100, 201 m). The tree, the reaction from green, the start tones,
 * the 12 s trace and its gear changes stay here. Best of this screen's runs alongside. One run per arm:
 * the run's end, the green timeout, the 취소 key or leaving the tab disarms. After a run, 이번 기록 상세: the 12 s graph or the
 * splits against the best before it, and each shift's RPM before and after (DragTrace; upstream 85e7f167 without its rankings).
 */
final class DragCluster extends ClusterKit {
    private static final int TX=0xfff4f9ff,MU=0xffabc0d3,AM=0xffffc35b,GR=0xff52f7b2,RD=0xffff586d,ACC=0xffa4d9ef;
    private static final Paint.Align L=Paint.Align.LEFT,C=Paint.Align.CENTER,R=Paint.Align.RIGHT;
    private static final int[] ROW_Y={94,131,171,220,270,320,371};
    private static final String[] LABEL={"반응 시간","0 → 60 km/h","0 → 100 km/h","201 m (1/8마일)","통과 속도"};
    private static final int[] SCALE={60,100};
    private static final String[] SECONDS={"0","3","6","9","12 s"};
    private static final Shader.TileMode CLAMP=Shader.TileMode.CLAMP;
    private final Shader face=new LinearGradient(268,52,740,245,heavy(0xff17324e),heavy(0xff0a1524),CLAMP);
    private final Shader foot=new LinearGradient(0,363,0,480,0x0004070d,0xff04070d,CLAMP);
    private final Shader stripe=new LinearGradient(282,0,792,0,heavy(0xff235579),heavy(0xff112840),CLAMP);
    private static final int SPEED=0xff71d8ff;
    private static final float GRAPH_X=324,GRAPH_W=416,BASE=458,HEIGHT=85;
    private final float[] segments=new float[4*(DragTrace.POINTS-1)];
    private final DragTrace trace=new DragTrace();
    ShiftGuide.Cue shift;
    /** 드래그 출발음 (pit_vehicle_ui drag_sound): VehicleDash loads it, the speaker key and 설정 → 알림음 change it. */
    static volatile boolean soundEnabled=true;
    private static volatile boolean soundChanged;
    static boolean consumeSoundChanged(){boolean c=soundChanged;soundChanged=false;return c;}
    static final int AMBER=1,GO=2,FOUL=3;
    private int light=-1,pending;
    private long lightSince;

    /** One cue per visible lens row. A brief retry covers a previous beep still closing its track.
     * Missed lights are never replayed later, including after cancel, muting or a hidden screen. */
    private void signal(int row){
        if(light==row)return;
        light=row;lightSince=now;
        pending=!soundEnabled||row<2?0:row==5?GO:row==6?FOUL:AMBER;
    }
    int cue(long time){
        if(!soundEnabled||time-lightSince>300||time<lightSince)pending=0;
        return pending;
    }
    void clearCue(){pending=0;}
    boolean showingNotice(){return notice;}
    boolean dismissNotice(){
        if(detail){detail=false;return true;}
        if(!notice)return false;
        notice=false;
        return true;
    }

    @Override void trim(){
        super.trim();
        drop();
        pause();
    }
    /** A brief pause (the home key, pause and resume without a stop) disarms the run even while the tree is still on screen (from upstream 1c53f192). */
    void pause(){notice=armed=detail=false;stoppedAt=treeAt=launchAt=-1;launch=0;lastAt=0;light=-1;pending=0;}
    private long stoppedAt=-1,treeAt=-1,launchAt=-1,lastAt;
    private boolean foul,armed,notice,moved,pedalReady;
    /** 이번 기록 상세 open, its left panel (0 graph, 1 비교) and its shift page; DriveStats' launch after the pedal's, ms. */
    private boolean detail;private int detailTab,shiftPage;private long offMs;
    /** The best of each before the last run (its 비교). */
    private final float[] prevBest={Float.NaN,Float.NaN,Float.NaN,Float.NaN,Float.NaN};
    /** Why the last arm ended, shown until the next one: 0 none, 1 run complete, 2 green timed out. */
    private int outcome;
    private static final long GREEN_WAIT=10000;
    private static final int KL=14,KT=400,KR=254,KB=466;   // the key, under the tree
    /** DriveStats' launch (its launchAt) this run shows; 0 until the engine has seen it. */
    private long launch;
    final float[] cur=new float[5],best={Float.NaN,Float.NaN,Float.NaN,Float.NaN,Float.NaN};   // reaction, 0-60, 0-100, 201 m, trap
    { themed=true; java.util.Arrays.fill(cur,Float.NaN); b=info=true; }   // B (Look, owner 12-19)

    @Override protected void draw(Canvas c){
        float v=v(7);long gap=lastAt==0?0:now-lastAt;lastAt=now;
        if(gap>2000){launchAt=-1;treeAt=-1;stoppedAt=-1;armed=false;}   // a hidden tab is no run
        boolean stopped=!Float.isNaN(v)&&v<0.5f;
        // the pedals (upstream 85e7f167): the brake switch, else the brake pressure; the accelerator %
        float gas=v(9),sw=v(Telemetry.BRAKE_SWITCH),bar=v(10);
        boolean pedals=!Float.isNaN(gas)&&(!Float.isNaN(sw)||!Float.isNaN(bar)),brake=pedals&&Telemetry.braking(sw,bar),held=stopped&&brake&&gas<=1;
        if(held){if(stoppedAt<0)stoppedAt=now;if(armed&&treeAt<0&&now-stoppedAt>1500){treeAt=now;foul=false;pedalReady=true;}}
        else stoppedAt=-1;
        long green=treeAt<0?-1:treeAt+2000;
        if(launchAt<0&&treeAt>=0){
            long pressedAt=now-s[9].age(snapAt);   // the accelerator's packet, not this frame's time
            if(!pedals)pedalReady=false;else if(gas<=1)pedalReady=true;
            if(pedalReady&&!brake&&gas>=3&&pressedAt>=treeAt){
                launchAt=pressedAt;launch=0;offMs=0;moved=false;foul=launchAt<green;detail=false;
                trace.reset();java.util.Arrays.fill(cur,Float.NaN);cur[0]=(launchAt-green)/1000f;
            }else if(now-green>GREEN_WAIT||!Float.isNaN(v)&&v>3){treeAt=-1;armed=false;outcome=2;}   // rolled off without the pedal: no run
            else if(pedals&&gas>=3)pedalReady=false;   // the brake let go onto a held throttle is no launch
        }
        if(launchAt>=0&&!Float.isNaN(v)&&v>=0.5f)moved=true;
        if(launchAt>=0&&stopped&&moved)finish();
        if(launchAt>=0&&!moved&&now-launchAt>5000){launchAt=treeAt=-1;armed=false;outcome=2;}   // the pedal but no move
        if(launchAt>=0&&st!=null){
            if(launch==0&&st.launchAt>treeAt){launch=st.launchAt;offMs=launch-launchAt;}   // DriveStats' crossing: the splits run from it
            if(launch!=0&&st.launchAt==launch){cur[1]=st.launch60;cur[2]=st.launch100;cur[3]=st.eighthS;cur[4]=st.eighthTrap;}
        }
        float e=launchAt<0?Float.NaN:(now-launchAt)/1000f,dist=dist();
        if(launchAt>=0&&!Float.isNaN(v))trace.record(now-launchAt,v,revs(),s[0].age(snapAt),s[8],prof.trans==VehicleProfile.Trans.MT?s[Telemetry.CLUTCH]:null,snapAt);
        if(launchAt>=0&&e>20)finish();   // also with no speed coming in: the run must end and the key work again
        boolean staged=treeAt>=0&&launchAt<0;
        float since=treeAt<0?-1:(now-treeAt)/1000f;
        boolean greenOn=(staged&&since>=2)||(launchAt>=0&&!foul&&now-launchAt<1200);
        String state=launchAt>=0?(foul?t("부정 출발"):"GO"):staged?(since<2?t("곧 출발"):Fmt.f(t("출발 · %d초"),(int)Math.ceil((green+GREEN_WAIT-now)/1000f))):armed?(!pedals?t("페달 신호 대기"):held?t("정지 유지 · 곧 트리 시작"):t("브레이크 밟고 정차"))
            :outcome==1?t("측정 완료"):outcome==2?t("시간 초과 · 취소됨"):t("측정 준비를 눌러 시작");
        int ink=launchAt>=0?(foul?RD:GR):greenOn?GR:armed?AM:outcome==1?GR:ACC;
        up=ey>0;wx=up?0:ex;
        fill(c,0,52,800+Math.max(0,ex),480+ey,0xff070e18);
        ask();boolean wait=art==null&&loading!=null&&treeAt<0&&launchAt<0;   // the pictures are a few frames away: a bare ground, no other tree for a blink
        if(art!=null)picture(c,armed&&stopped||staged,staged);else if(wait)fill(c,0,52,268,480,0xff0b0d0f);else treeBody(c);
        int row=launchAt>=0&&foul?6:greenOn?5:-1;
        if(staged&&!greenOn){
            for(int k=1;k<=3;k++)if(since>=k*.5f&&since<k*.5f+.4f)row=k+1;
        }
        signal(row);
        if(!wait)lamps(c,armed&&stopped||staged,staged);
        if(art==null)shaded(c,0,363,268,480,foot);
        fill(c,267,52,269,480,0xff2a4762);
        if(detail){runDetails(c);return;}
        action(c);
        if(up)column(c,state,ink,v,e,dist);else header(c,state,ink,v,e,dist);
        times(c);
        graph(c);
        if(notice)safetyNotice(c);
    }

    private static final int LEFT=116,CANCEL_END=356,CONFIRM=372,RIGHT=684,TOP=316,BOTTOM=382;

    private void safetyNotice(Canvas c){
        fill(c,0,52,800,480,0xcf020812);
        round(c,88,116,712,410,Look.R_WIN,Look.S1);   // the Win frame: a face, no edge, pill keys (owner 12-20 remnants 3)
        ring(c,135,161,16,2.5f,ACC);
        dot(c,135,154,2.2f,ACC);
        line(c,135,159,135,170,3,ACC);
        bold(c,t("측정 전 확인"),169,171,25,TX,L);
        bold(c,t("안전한 곳에서만 측정"),LEFT,238,24,ACC,L);
        bold(c,t("주변 사람 · 차량 먼저 확인"),LEFT,276,20,TX,L);
        round(c,LEFT,TOP,CANCEL_END,BOTTOM,(BOTTOM-TOP)/2f,Look.S2);
        round(c,CONFIRM,TOP,RIGHT,BOTTOM,(BOTTOM-TOP)/2f,Look.accent());
        bold(c,t("취소"),(LEFT+CANCEL_END)/2,357,22,TX,C);
        bold(c,t("확인 · 준비"),(CONFIRM+RIGHT)/2,357,22,Look.onAccent(),C);
    }

    /** Consume body touches while the notice is visible. Only a complete tap on confirm can arm. */
    boolean noticeTap(float x,float y,float downX,float downY){
        if(!notice)return false;
        if(y>=TOP&&y<=BOTTOM&&downY>=TOP&&downY<=BOTTOM){
            if(x>=CONFIRM&&x<=RIGHT&&downX>=CONFIRM&&downX<=RIGHT)arm(true);
            else if(x>=LEFT&&x<=CANCEL_END&&downX>=LEFT&&downX<=CANCEL_END)notice=false;
        }
        return true;
    }

    /** Its own navy faces, lines and muted ink to the info screens' charcoal (owner 12-19 item 366: "too blue"), at the same
     *  brightness with a trace of the old hue. A colour of the theme's table and the bright blue accents (ready key, lit gear) stay. */
    static int heavy(int c){
        int r=(c>>16)&255,g=(c>>8)&255,b=c&255,mx=Math.max(r,Math.max(g,b)),d=mx-Math.min(r,Math.min(g,b)),l=(2*r+5*g+b)/8;
        if(b!=mx||l>110&&d>48)return c;
        int out=c&0xff000000;float[] k={.92f,1f,1.06f};int[] o={r,g,b};
        for(int i=0;i<3;i++)out|=Math.min(255,Math.round(l*k[i]*.85f+o[i]*.15f))<<(16-8*i);
        return out;
    }
    @Override protected int col(int c){int k=super.col(c);return Theme.role(c&0xffffff)<0?heavy(k):k;}

    private void shaded(Canvas c,float x,float y,float right,float bottom,Shader shader){
        shaded(c,x,y,right,bottom,shader,255);
    }

    private void shaded(Canvas c,float x,float y,float right,float bottom,Shader shader,int alpha){
        p.setStyle(Paint.Style.FILL);p.setColor((alpha<<24)|0xffffff);p.setShader(shader);
        c.drawRect(x,y,right,bottom,p);p.setShader(null);
    }

    /** On the ready key and the chosen tab, both in the accent (owner 12-24): the dark ink, or white where it reads better (와인). */
    private static int onKey(){int a=Theme.current().map(ACC);return Theme.contrast(0xff061827,a)>=Theme.contrast(0xffffffff,a)?0xff061827:0xffffffff;}
    private void action(Canvas c){
        boolean running=launchAt>=0;
        int bg=running?0xf1102231:armed?0xfa251f18:ACC;
        int ink=running?(foul?RD:GR):armed?AM:onKey();
        round(c,KL,KT,KR,KB,12,bg);
        if(running||armed)outline(c,KL,KT,KR,KB,12,1.5f,ink);   // B: a frame only for a state (running, armed), not at rest (owner 12-20 remnants 4)
        String name=running?t("측정 중"):armed?t("취소"):t("측정 준비");
        float x=(KL+KR-width(name,24,Typeface.DEFAULT_BOLD))*.5f-20;
        if(running)dot(c,x+8,433,8,ink);
        else if(armed)round(c,x,425,x+16,441,3,ink);
        else{
            // Start flag.
            line(c,x-3,422,x-3,445,2,ink);
            for(int i=0;i<4;i++)for(int j=0;j<3;j++)if((i+j)%2==0)
                fill(c,x+5*i,422+5*j,x+5*i+5,427+5*j,ink);
        }
        bold(c,name,x+36,442,24,ink,L);
    }

    /** Metres since the launch: DriveStats' (its 400 m count), 0 before the engine has seen the launch. */
    private float dist(){return st!=null&&launch!=0&&st.quarterStart==launch?st.quarterDist:0;}
    /** The phone's shape (ClusterKit.ex, ey): lying down, the right side wx wider; upright, the graph taller and the header as a
     *  column (800..1118, right of the car's screen) for the tree's side, its numbers larger. */
    private float wx;private boolean up;private static final float COLUMN=531;
    private void column(Canvas c,String state,int ink,float speed,float elapsed,float dist){
        c.save();c.translate(COLUMN,0);
        shaded(c,269,52,587,480,face);
        bold(c,"DRAG",288,85,21,TX,L);speaker(c);bold(c,state,288,122,17,ink,L);
        leds(c,288,137,18.6f,15,16);
        bold(c,shift!=null&&shift.shift?"SHIFT ↑":"SHIFT",288,177,14,shift!=null&&shift.shift?TX:MU,L);
        float u=width("rpm",13,Typeface.DEFAULT_BOLD);bold(c,"rpm",568,177,13,MU,R);bold(c,fmt("%,.0f",RpmText.step(revs())),562-u,177,20,TX,R);
        String kmh=fmt("%.0f",speed);bold(c,kmh,284,296,126,TX,L);bold(c,"km/h",290+width(kmh,126,Typeface.DEFAULT_BOLD),294,18,ACC,L);
        gearBox(c,288,322,356,382,34);
        boolean live=launchAt>=0;float time=live?elapsed:best[2];
        bold(c,Float.isNaN(time)?"—":Fmt.f("%.2f",time),542,380,62,live?ink:TX,R);bold(c,"s",568,379,23,MU,R);
        bold(c,live?t("경과 시간"):t("최고  0 → 100 km/h"),568,408,14,MU,R);
        under(c,live,dist,440);
        fill(c,288,456,568,460,0xff2c4862);if(live)fill(c,288,456,288+280*clamp(dist/201,0,1),460,ink);
        c.restore();
    }
    private void gearBox(Canvas c,float l,float t,float r,float b,float size){
        boolean lit=shift!=null&&shift.shift;
        round(c,l,t,r,b,8,lit?0xffa6e6ff:0xff0a1828);
        bold(c,"GEAR",(l+r)/2,t+(b-t)*.29f,11,lit?0xff0a1828:MU,C);
        bold(c,gear(),(l+r)/2,t+(b-t)*.867f,size,lit?0xff0a1828:ACC,C);
    }
    /** The metres of the run, else the clutches (a 6MT: the distance's name). */
    private void under(Canvas c,boolean live,float dist,float y){
        float odd=v(Telemetry.CLUTCH_ODD),even=v(Telemetry.CLUTCH_EVEN);
        if(live)bold(c,Fmt.f(dist<201?"%.0f m  /  201 m":"%.0f m",dist),290,y,15,TX,L);
        else if(!Float.isNaN(odd)||!Float.isNaN(even)){
            int heat=Math.max(Telemetry.clutchLevel(odd),Telemetry.clutchLevel(even));
            bold(c,String.format(Locale.US,t("클러치 홀 %s° · 짝 %s°"),fmt("%.0f",odd),fmt("%.0f",even)),290,y,14,heat==2?RD:heat==1?AM:MU,L);
        }else bold(c,"201 m   /   1/8 MILE",290,y,14,MU,L);
    }
    private void header(Canvas c,String state,int ink,float speed,float elapsed,float dist){
        shaded(c,269,52,800+wx,195,face);
        bold(c,"DRAG",288,85,21,TX,L);
        speaker(c);
        bold(c,state,780+wx,85,17,ink,R);
        shiftLights(c);
        String kmh=fmt("%.0f",speed);
        bold(c,kmh,286,164,59,TX,L);
        float labelX=294+width(kmh,59,Typeface.DEFAULT_BOLD);
        bold(c,"km/h",labelX,162,17,ACC,L);
        gearBox(c,478+wx/2,121,534+wx/2,166,26);
        boolean live=launchAt>=0;
        float time=live?elapsed:best[2];
        String readout=Float.isNaN(time)?"—":Fmt.f("%.2f",time);   // 2 places as 기록 (owner 12-18: the same number)
        bold(c,readout,754+wx,162,51,live?ink:TX,R);
        bold(c,"s",777+wx,161,23,MU,R);
        String label=live?t("경과 시간"):t("최고  0 → 100 km/h");
        bold(c,label,779+wx,185,14,MU,R);
        under(c,live,dist,185);
        fill(c,288,192,780+wx,195,0xff2c4862);
        if(live)fill(c,288,192,288+(492+wx)*clamp(dist/201,0,1),195,ink);
    }

    private float revs(){return s[0].age(snapAt)<=500?v(0):Float.NaN;}

    /** Use the live F1 cue even during the lamp test. No simulated RPM or gear advice. */
    private void shiftLights(Canvas c){
        boolean up=shift!=null&&shift.shift;
        bold(c,up?"SHIFT ↑":"SHIFT",288,112,14,up?TX:MU,L);
        leds(c,351,99,22+wx/15,19+wx/15,14);
        bold(c,fmt("%,.0f",RpmText.step(revs())),746+wx,113,18,TX,R);
        bold(c,"rpm",780+wx,112,13,MU,R);
    }
    /** The fifteen lights from x, y: step apart, w x h each, a wider gap after each five. */
    private void leds(Canvas c,float x0,float y,float step,float w,float h){
        boolean up=shift!=null&&shift.shift,flash=up&&blink(now,420);int leds=shift==null?0:shift.leds;
        for(int i=0;i<15;i++){
            float x=x0+step*i+4*(i/5);
            int ink=up?(flash?0xffe2f9ff:0xff46bcff):i<5?GR:i<10?AM:RD;
            boolean lit=up||i<leds;
            round(c,x,y,x+w,y+h,3,0xff06101b);
            round(c,x+1,y+1,x+w-1,y+h-1,2,lit?ink:0xff294256);
            if(lit)fill(c,x+3,y+2,x+w-3,y+4,0x9affffff);
        }
    }

    private void speaker(Canvas c){
        int ink=soundEnabled?ACC:MU;
        round(c,423,59,470,94,8,0x99070f1a);
        outline(c,423,59,470,94,8,1,soundEnabled?0xff3b6584:0xff304356);
        fill(c,434,73,440,81,ink);
        path.reset();path.moveTo(439,73);path.lineTo(445,68);path.lineTo(445,86);path.lineTo(439,81);path.close();
        poly(c,ink);
        if(soundEnabled){
            DialArt.arc(c,444,77,8,-47,94,2,col(ink));
            DialArt.arc(c,444,77,13,-48,96,2,col(ink));
        }else{
            line(c,450,73,458,81,2,RD);
            line(c,450,81,458,73,2,RD);
        }
    }

    private void times(Canvas c){
        bold(c,t("기록"),295,214,14,MU,L);
        if(canDetail()){round(c,478+wx*.6f,199,622+wx*.6f,219,10,0xff214663);bold(c,t("이번 기록 상세")+"  ›",550+wx*.6f,214,14,ACC,C);}
        else bold(c,t("이번"),615+wx*.6f,214,14,TX,R);
        bold(c,t("최고"),779+wx,214,14,AM,R);
        for(int i=0;i<5;i++){
            int y=237+24*i;
            c.save();
            if(entryPhase<1)c.translate(18*DashMotion.remaining(entryPhase,.06f+i*.065f,.43f),0);
            if(i==2){
                if(b){p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);p.setShader(stripe);r.set(282,y-18,787+wx,y+6);c.drawRoundRect(r,12,12,p);p.setShader(null);}else{shaded(c,282,y-18,787+wx,y+6,stripe);   // B: the row on a pill, its old stripe colours
                fill(c,282,y-18,286,y+6,ACC);}
            }else if(i==0||i==3)fill(c,289,y+6,780+wx,y+7,0xff1c2c40);
            bold(c,t(LABEL[i]),295,y,16,i==2?TX:MU,L);
            bold(c,val(cur[i],i),615+wx*.6f,y,18,i==0&&cur[0]<0?RD:TX,R);
            bold(c,val(best[i],i),779+wx,y,18,AM,R);
            c.restore();
        }
    }

    private float graphX(float ms){return GRAPH_X+(GRAPH_W+wx)*ms/DragTrace.WINDOW_MS;}

    private void graph(Canvas c){
        float BASE=DragCluster.BASE+ey,HEIGHT=DragCluster.HEIGHT+ey,right=741+wx;
        fill(c,269,343,800+wx,480+ey,0xff0d1b2a);
        bold(c,"km/h",315,362,14,SPEED,R);
        bold(c,"RPM",750+wx,362,14,AM,L);
        if(armed&&launchAt<0||trace.changes==0)
            bold(c,t(armed&&launchAt<0?"초록불 · 브레이크 떼고 가속":armed||notice||trace.size>0?"출발 후 12초 기록":"안전한 곳에서만 측정"),532+wx/2,362,13,MU,C);
        for(int speed:SCALE){
            float y=BASE-speed/trace.top*HEIGHT;
            fill(c,GRAPH_X,y,right,y+1,0xff25394d);
            bold(c,speed==60?"60":"100",315,y+4,13,SPEED,R);
        }
        for(int rpm=2000;rpm<=6000;rpm+=2000){
            float y=BASE-rpm/8000f*HEIGHT;
            fill(c,right-6,y,right,y+1,AM);
            bold(c,rpm==2000?"2k":rpm==4000?"4k":"6k",750+wx,y+4,13,AM,L);
        }
        for(int i=0;i<SECONDS.length;i++){
            float x=GRAPH_X+i*(GRAPH_W+wx)/4;
            fill(c,x,373,x+1,BASE,0xff243749);
            bold(c,SECONDS[i],x,474+ey,12,MU,C);
        }
        fill(c,GRAPH_X,BASE,right,BASE+1,0xff486179);
        changeMarkers(c);
        plot(c,trace.rpm,8000,AM);
        plot(c,trace.speed,trace.top,SPEED);
        for(int i=1;i<=2;i++){
            float t=cur[i];
            if(!Float.isNaN(t)&&t*1000+offMs<=DragTrace.WINDOW_MS){
                float x=graphX(t*1000+offMs),y=BASE-SCALE[i-1]/trace.top*HEIGHT;
                dot(c,x,y,5,0xff0d1b2a);dot(c,x,y,3.5f,TX);
            }
        }
    }

    private void plot(Canvas c,float[] data,float max,int ink){plot(c,data,max,ink,GRAPH_X,GRAPH_W+wx,BASE+ey,HEIGHT+ey,2.5f);}
    private void plot(Canvas c,float[] data,float max,int ink,float left,float w,float base,float height,float stroke){
        int n=0;
        float lastX=0,lastY=Float.NaN;
        for(int i=0;i<trace.size;i++){
            float x=left+w*trace.time[i]/DragTrace.WINDOW_MS,y=base-clamp(data[i]/max,0,1)*height;
            if(i>0&&!Float.isNaN(lastY)&&!Float.isNaN(y)&&trace.time[i]-trace.time[i-1]<=500){
                segments[n++]=lastX;segments[n++]=lastY;segments[n++]=x;segments[n++]=y;
            }
            lastX=x;lastY=y;
        }
        if(n>0){
            p.setColor(col(ink));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLines(segments,0,n,p);
            p.setStrokeCap(Paint.Cap.BUTT);
        }
        if(!Float.isNaN(lastY))dot(c,lastX,lastY,3.6f,ink);
    }

    private void changeMarkers(Canvas c){
        // The tick always stays on the true timestamp. Compact labels for close shifts.
        float left=GRAPH_X;
        for(int i=0;i<trace.changes;i++){
            float x=graphX(trace.changeTime[i]);
            float right=i+1<trace.changes?(x+graphX(trace.changeTime[i+1]))*.5f-2:GRAPH_X+GRAPH_W+wx;
            line(c,x,369,x,BASE+ey,1.4f,0xa0d8e7f5);
            dot(c,x,369,2.5f,TX);
            float size=13,space=right-left;
            String text=trace.detail[i];
            float w=width(text,size,Typeface.DEFAULT_BOLD);
            if(w>space){
                text=trace.change[i];
                size=12;
                w=width(text,size,Typeface.DEFAULT_BOLD);
            }
            if(w<=space)bold(c,text,clamp(x,left+w/2,right-w/2),362,size,TX,C);
            left=right+4;
        }
    }

    private void finish(){
        if(launchAt<0)return;
        System.arraycopy(best,0,prevBest,0,best.length);
        if(!foul&&!Float.isNaN(cur[0])&&(Float.isNaN(best[0])||cur[0]<best[0]))best[0]=cur[0];
        for(int i=1;i<4;i++)if(!Float.isNaN(cur[i])&&(Float.isNaN(best[i])||cur[i]<best[i]))best[i]=cur[i];
        if(!Float.isNaN(cur[4])&&(Float.isNaN(best[4])||cur[4]>best[4]))best[4]=cur[4];
        launchAt=-1;treeAt=-1;armed=false;outcome=1;
    }
    private static final float[] SOUND_BOX={419,58,475,99};   // the 소리 switch
    @Override void taps(Taps t){
        if(detail){t.add("drag.close","close","",D_CLOSE[0],D_CLOSE[1],D_CLOSE[2],D_CLOSE[3],Taps.TAP);
            for(int k=0;k<2;k++)t.add("drag.tab."+k,k==0?"graph":"compare",k==detailTab?"on":"",D_TAB_L+k*D_TAB_STEP,D_CLOSE[1],D_TAB_L+k*D_TAB_STEP+D_TAB_W,D_CLOSE[3],Taps.TAP);
            if(pages()>1){t.add("drag.shift.prev","‹","",635,108,690,154,Taps.TAP);t.add("drag.shift.next","›","",729,108,784,154,Taps.TAP);}
            return;}
        if(notice){t.add("drag.confirm","confirm","",CONFIRM,TOP,RIGHT,BOTTOM,Taps.TAP);t.add("drag.cancel","cancel","",LEFT,TOP,CANCEL_END,BOTTOM,Taps.TAP);return;}
        float at=up?COLUMN:0;t.add("drag.sound","sound (makes sound: no test)",soundEnabled?"on":"off",SOUND_BOX[0]+at,SOUND_BOX[1],SOUND_BOX[2]+at,SOUND_BOX[3],Taps.TAP);
        if(launchAt<0)t.add("drag.key",armed?"disarm":"arm","",KL,KT,KR,KB,Taps.TAP);
        if(canDetail())t.add("drag.detail","이번 기록 상세","",280,196,800,480,Taps.TAP);}
    @Override boolean tap(float x,float y){
        if(detail){
            if(x>=D_CLOSE[0]&&y<D_CLOSE[3]+6)detail=false;
            else if(y<D_CLOSE[3]+6&&x>=D_TAB_L&&x<D_TAB_L+2*D_TAB_STEP)detailTab=(int)((x-D_TAB_L)/D_TAB_STEP);
            else if(pages()>1&&y>=108&&y<=154){if(x>=635&&x<690)shiftPage=(shiftPage+pages()-1)%pages();if(x>=729&&x<=784)shiftPage=(shiftPage+1)%pages();}
            return true;}
        if(notice)return noticeTap(x,y,x,y);
        if(canDetail()&&x>=280&&y>=196){detail=true;shiftPage=0;return true;}
        if(x>=SOUND_BOX[0]&&x<SOUND_BOX[2]&&y>=SOUND_BOX[1]&&y<SOUND_BOX[3]){
            soundEnabled=!soundEnabled;soundChanged=true;pending=0;return true;
        }
        if(x<KL||x>KR||y<KT||y>KB||launchAt>=0)return false;   // no key while a run is timed
        if(armed)arm(false);else notice=true;
        return true;
    }
    /** Armed (the notice answered) or not any more. Not while a run is timed. */
    void arm(boolean on){if(launchAt>=0||on&&armed)return;notice=false;armed=on;treeAt=-1;outcome=0;pending=0;}
    boolean armed(){return armed;}
    // ---- 이번 기록 상세 (upstream 85e7f167's run details, this screen's runs only) ----
    private static final float[] D_CLOSE={675,61,782,99};private static final float D_TAB_L=150,D_TAB_W=86,D_TAB_STEP=92;
    private static final String[] TABS={"반응","0–60","0–100","201 m","통과 속도"},SPLITS={"0–60","0–100","60–100","201 m"};
    private boolean canDetail(){return !phone&&outcome==1&&!armed&&launchAt<0&&trace.size>0;}
    private int pages(){return (trace.shiftCount+1)/2;}
    private static String num(int n){return n<0?"—":Integer.toString(n);}
    private void runDetails(Canvas c){
        fill(c,0,52,800,480,0xff091522);
        bold(c,t("이번 기록"),24,86,21,foul?RD:TX,L);
        for(int k=0;k<2;k++){float l=D_TAB_L+k*D_TAB_STEP;boolean on=k==detailTab;
            round(c,l,D_CLOSE[1],l+D_TAB_W,D_CLOSE[3],(D_CLOSE[3]-D_CLOSE[1])/2,on?ACC:0xff20354a);
            bold(c,t(k==0?"그래프":"비교"),l+D_TAB_W/2,86,16,on?onKey():TX,C);}
        round(c,D_CLOSE[0],D_CLOSE[1],D_CLOSE[2],D_CLOSE[3],(D_CLOSE[3]-D_CLOSE[1])/2,0xff214663);
        bold(c,t("닫기"),(D_CLOSE[0]+D_CLOSE[2])/2,86,17,TX,C);
        float mid=cur[2]-cur[1];
        if(mid>0)bold(c,"60–100  "+Fmt.f("%.2f s",mid),660,86,17,GR,R);
        round(c,16,108,464,385,12,0xff102234);
        round(c,476,108,784,385,12,0xff102234);
        bold(c,t("최고 속도"),92,131,14,MU,C);
        bold(c,(trace.topSpeed>0?Integer.toString(trace.topSpeed):"—")+" km/h",92,158,22,SPEED,C);
        bold(c,t("출발 RPM"),240,131,14,MU,C);
        bold(c,num(trace.launchRpm),240,158,22,AM,C);
        bold(c,t("최고 RPM"),388,131,14,MU,C);
        bold(c,num(trace.peakRpm),388,158,22,AM,C);
        fill(c,165,122,166,159,0xff2b4258);fill(c,314,122,315,159,0xff2b4258);
        if(detailTab==0)detailTrace(c);else splitBars(c);
        shiftBars(c);
        for(int i=0;i<5;i++){
            int x=16+i*155;
            round(c,x,396,x+148,468,9,0xff142a40);
            bold(c,t(TABS[i]),x+74,420,16,MU,C);
            bold(c,val(cur[i],i),x+74,453,22,i==0&&cur[0]<0?RD:TX,C);
        }
    }
    private void detailTrace(Canvas c){
        int rpmMax=Math.max(8000,4000*((trace.peakRpm+3999)/4000));float kmhMax=trace.top;
        final int x0=61,x1=420,y0=210,y1=346;
        for(int i=0;i<=4;i++){
            float y=y1-(y1-y0)*i/4f,x=x0+(x1-x0)*i/4f;
            line(c,x0,y,x1,y,1,0xff30465a);line(c,x,y0,x,y1,1,0xff243c51);
            bold(c,fmt("%.0f",kmhMax*i/4),53,y+5,13,SPEED,R);
            bold(c,i==0?"0":(rpmMax*i/4000)+"k",428,y+5,13,AM,L);
            bold(c,SECONDS[i],x,371,14,MU,C);
        }
        bold(c,"km/h",30,196,14,SPEED,L);
        bold(c,"RPM",449,196,14,AM,R);
        float last=-100;
        for(int i=0;i<trace.changes;i++){
            float x=x0+(x1-x0)*trace.changeTime[i]/(float)DragTrace.WINDOW_MS;
            line(c,x,y0,x,y1,1.6f,0xff87a4bc);
            float tx=clamp(x,x0+20,x1-20);
            if(tx-last>=40){bold(c,trace.change[i],tx,y0-4,14,TX,C);last=tx;}
        }
        plot(c,trace.speed,kmhMax,SPEED,x0,x1-x0,y1,y1-y0,3.5f);
        plot(c,trace.rpm,rpmMax,AM,x0,x1-x0,y1,y1-y0,3.5f);
    }
    /** This run's splits (blue) against the best before it (amber), longer is slower. */
    private void splitBars(Canvas c){
        float[] me=split(cur),was=split(prevBest);float scale=0;
        for(int i=0;i<4;i++){if(me[i]>scale)scale=me[i];if(was[i]>scale)scale=was[i];}
        fill(c,32,192,44,202,SPEED);bold(c,t("이번"),50,202,13,MU,L);
        fill(c,110,192,122,202,AM);bold(c,t("이전 최고"),128,202,13,MU,L);
        for(int i=0;i<4;i++){
            int y=236+i*38;
            bold(c,SPLITS[i],32,y+5,16,TX,L);
            round(c,110,y-11,344,y-1,4,0xff263d52);round(c,110,y+1,344,y+11,4,0xff263d52);
            if(me[i]>0)round(c,110,y-11,110+234*me[i]/scale,y-1,4,SPEED);
            if(was[i]>0)round(c,110,y+1,110+234*was[i]/scale,y+11,4,AM);
            bold(c,me[i]>0?Fmt.f("%.2f",me[i]):"—",449,y-1,15,me[i]>0?TX:MU,R);
            bold(c,was[i]>0?Fmt.f("%.2f",was[i]):"—",449,y+13,13,AM,R);
        }
    }
    private static float[] split(float[] r){float m=r[2]-r[1];return new float[]{r[1],r[2],m>0?m:Float.NaN,r[3]};}
    private void shiftBars(Canvas c){
        int pages=pages();
        bold(c,t("변속 RPM"),492,138,18,TX,L);
        if(pages>1){
            round(c,644,114,685,151,7,0xff244360);
            round(c,734,114,775,151,7,0xff244360);
            bold(c,"‹",664,140,25,TX,C);bold(c,"›",754,140,25,TX,C);
            bold(c,(shiftPage+1)+"/"+pages,709,138,15,TX,C);
        }
        if(pages==0){bold(c,t("변속 없음"),630,265,17,MU,C);return;}
        int scale=Math.max(8000,4000*((trace.peakRpm+3999)/4000));
        for(int k=0;k<2;k++){
            int n=2*shiftPage+k;if(n>=trace.shiftCount)break;
            int j=DragTrace.SHIFT*n,y=181+114*k;int[] r=trace.shifts;
            fill(c,491,y-26,769,y-25,0xff30465a);
            bold(c,r[j]+"→"+r[j+1],492,y,21,TX,L);
            bold(c,Fmt.f("%.2f s",r[j+2]/1000.0),618,y,16,MU,C);
            bold(c,r[j+3]+" km/h",769,y,16,SPEED,R);
            for(int i=0;i<2;i++){
                int rpm=r[j+4+i],ink=i==0?AM:GR,base=y+27+31*i;
                bold(c,t(i==0?"변속 전":"변속 후"),492,base+6,14,ink,L);
                round(c,551,base-7,698,base+7,4,0xff283f53);
                if(rpm>0)round(c,551,base-7,551+147f*rpm/scale,base+7,4,ink);
                bold(c,num(rpm),769,base+7,21,rpm<0?MU:ink,R);
            }
        }
    }
    private static String val(float x,int i){return Float.isNaN(x)?"—":i==4?Fmt.f("%.0f km/h",x):Fmt.f("%.2f s",x);}
    private static Shader lens(int color,int edge){
        return new RadialGradient(0,0,2,
            new int[]{0xfffafff7,color,edge,0xaf000000|(edge&0xffffff),0x50000000|(edge&0xffffff),edge&0xffffff},
            new float[]{0,.21f,.43f,.5f,.61f,1},CLAMP);
    }
    private final Shader white=lens(0xfffffde1,0xffffce64),yellow=lens(0xffffe86a,0xffff9400),
        emerald=lens(0xffaffeac,0xff00f77c),red=lens(0xffff9183,0xffff1229);

    // The entry is a silent lamp test. Each pair stays lit as the next joins it, then all
    // fade together so neither green nor red is mistaken for a start or a foul.
    private static int entryAlpha(float phase,int row){
        float rise=clamp((phase-.03f-.10f*row)/.05f,0,1);
        float fade=clamp((1-phase)/.18f,0,1);
        return Math.round(255*rise*fade*fade*(3-2*fade));
    }

    /** The drawn tree, where the pictures cannot be read: a dark sky over the strip, the post, PRE-STAGE / STAGE plates and the unlit lenses
     *  (same centres as upstream's 268 x 428 artwork). Plain shapes, a few dozen draws. */
    private void treeBody(Canvas c){
        fill(c,0,400,268,480,0xff0b1219);
        line(c,0,400,268,400,1,0xff23384c);
        fill(c,129,60,139,396,0xff1a232c);
        for(int i=0;i<2;i++){int y=ROW_Y[i]-24;round(c,80,y-14,188,y+2,3,0xff151d25);bold(c,i==0?"PRE-STAGE":"STAGE",134,y-2,11,0xffc8d4de,C);}
        for(int i=0;i<ROW_Y.length;i++){
            int y=ROW_Y[i],x=i<2?101:98;float radius=i<2?10:18.5f;
            for(int side=0;side<2;side++){int cx=side==0?x:268-x;dot(c,cx,y,radius+4,0xff213141);dot(c,cx,y,radius,0xff080d12);}
        }
    }
    // ---- the baked tree (owner 12-23; scripts/drag_tree_render.py, drag_tree_pack.py): a base and each row's light over it ----
    /** The phone's own assets (2x WebP, Board); null: the car's (ClusterKit.ASSETS, 1x PNG). Neither, or unreadable: treeBody. */
    static volatile android.content.res.AssetManager PHONE;
    private static final class Art{
        android.graphics.Bitmap base;final android.graphics.Bitmap[] lit=new android.graphics.Bitmap[7];final int[] at=new int[28];   // at: x0 y0 x1 y1 a row
        void free(){base=recycle(base);recycle(lit);}
        static Art read(){
            android.content.res.AssetManager a=PHONE!=null?PHONE:ASSETS;String ext=PHONE!=null?".webp":".png";if(a==null)return null;
            Art t=new Art();
            try{java.util.Scanner q=new java.util.Scanner(a.open("drag/tree.txt"));try{for(int i=0;i<28;i++)t.at[i]=q.nextInt();}finally{q.close();}
                t.base=image(a,"drag/base"+ext);for(int i=0;i<7;i++)t.lit[i]=image(a,"drag/r"+i+ext);
                return t;
            }catch(java.io.IOException e){android.util.Log.w("VehicleDash","drag tree: "+e);}
            catch(java.util.NoSuchElementException e){android.util.Log.w("VehicleDash","drag tree: "+e);}
            catch(OutOfMemoryError e){android.util.Log.w("VehicleDash","drag tree: "+e);}
            t.free();return null;
        }
        private static android.graphics.Bitmap image(android.content.res.AssetManager a,String name)throws java.io.IOException{
            android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inScaled=false;
            java.io.InputStream in=a.open(name);try{android.graphics.Bitmap b=android.graphics.BitmapFactory.decodeStream(in,null,o);if(b==null)throw new java.io.IOException(name);return b;}finally{in.close();}
        }
    }
    private final Paint pic=new Paint(Paint.FILTER_BITMAP_FLAG);
    private volatile Art art;private volatile Thread loading;private boolean none;
    /** Reads the pictures on a thread of their own, from the screen's first frame: the tree's clock (draw's now) never waits. */
    private synchronized void ask(){
        if(art!=null||loading!=null||none||PHONE==null&&ASSETS==null)return;
        loading=new Thread("drag-tree"){@Override public void run(){Art a=Art.read();
            synchronized(DragCluster.this){if(loading!=this){if(a!=null)a.free();return;}   // the screen was left meanwhile
                art=a;none=a==null;loading=null;}}};
        loading.start();
    }
    /** The car's 화면 list: this preview waits until the pictures are in (or are known to be none). */
    boolean ready(){ask();return loading==null;}
    /** The phone's previews, drawn once: read here. */
    void readNow(){synchronized(this){loading=null;}if(art==null&&!none){Art a=Art.read();synchronized(this){art=a;none=a==null;}}}
    /** The screen was left: the pictures go (1.1 MB, the phone's 4.5) and are read again on the way back. UI thread. */
    synchronized void drop(){loading=null;none=false;if(art!=null){art.free();art=null;}}
    private void picture(Canvas c,boolean pre,boolean staged){
        pic.setAlpha(255);r.set(0,52,268,480);c.drawBitmap(art.base,null,r,pic);
        bold(c,"PRE-STAGE",134,76.5f,13,pre?TX:MU,C);NumText.room=36;bold(c,"STAGE",134,103.5f,13,staged?TX:MU,C);NumText.room=0;   // between its two lamps
    }
    /** Lamp centres in upstream's native 268 x 428 artwork, translated below the dashboard strip. */
    private void lamps(Canvas c,boolean pre,boolean staged){
        boolean testing=entryPhase<1&&!armed&&launchAt<0;
        for(int i=0;i<ROW_Y.length;i++){
            boolean on=i==0?pre:i==1?staged:i==light;
            int alpha=testing?entryAlpha(entryPhase,i):on?255:0;
            if(alpha==0)continue;
            if(art!=null){pic.setAlpha(alpha);r.set(art.at[4*i],art.at[4*i+1],art.at[4*i+2],art.at[4*i+3]);c.drawBitmap(art.lit[i],null,r,pic);continue;}
            int y=ROW_Y[i],x=i<2?101:98;
            float radius=i<2?10:18.5f;
            Shader glow=i<2?white:i==5?emerald:i==6?red:yellow;
            for(int side=0;side<2;side++){
                int cx=side==0?x:268-x;

                c.save();c.translate(cx,y);c.scale(radius,radius);
                shaded(c,-2,-2,2,2,glow,alpha);c.restore();
                ring(c,cx,y,radius*.8f,1.3f,((148*alpha/255)<<24)|0xffffff);
                for(int j=-2;j<=2;j++){
                    float span=radius*(j==2||j==-2?.62f:.82f);
                    line(c,cx-span,y+j*radius*.28f,cx+span,y+j*radius*.28f,1,((73*alpha/255)<<24)|0xffffff);
                }
            }
        }
    }
}
