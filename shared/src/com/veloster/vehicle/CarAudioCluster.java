package com.veloster.vehicle;

import android.graphics.Canvas;

/** 카오디오 (41; owner 12-25, from upstream 89d5adef · 4c1937d4): six decks of our own (CarAudioFace) with the playing track, the 32
 *  bands or two level needles of the capture 카세트 and N앰프 use, and the car's own volume on the knob (VehicleVolume, only while
 *  a finger turns it). This class keeps the panel on show, has the next one made off the UI thread, and holds what moves. */
final class CarAudioCluster extends ClusterKit {
    // ---- what is picked, one number (audio_look): the deck, then 3 bits a deck: the display's distance from its first one, the
    // light (1: the theme's). 0 is all as delivered. A deck's own display is audio_own's.
    static int deck;static final int[] mode=new int[CarAudioFace.DECKS];static final boolean[] theme=new boolean[CarAudioFace.DECKS];
    static{look(0);}
    private static int first(int d){return d==CarAudioFace.WALNUT?CarAudioFace.NEEDLE:CarAudioFace.BARS;}
    static int look(){int v=deck;for(int i=0;i<CarAudioFace.DECKS;i++)v|=((mode[i]<CarAudioFace.MODES?stepped(mode[i],-first(i),CarAudioFace.MODES):0)|(theme[i]?4:0))<<(3+3*i);return v;}
    static void look(int v){
        if(v<0||(v&7)>=CarAudioFace.DECKS||v>>21!=0)v=0;
        deck=v&7;for(int i=0;i<CarAudioFace.DECKS;i++){int k=v>>(3+3*i)&7;mode[i]=(first(i)+((k&3)==3?0:k&3))%CarAudioFace.MODES;theme[i]=(k&4)!=0;}
    }
    /** The decks' own displays (audio_own, the car's only): 2 bits a deck, 0 the one audio_look says, 1 · 2 OWN's. Apart from
     *  audio_look: an app from before them takes a number with more bits as out of range and starts all decks over, on either end. */
    static int own(){int v=0;for(int i=0;i<CarAudioFace.DECKS;i++)for(int j=0;j<CarAudioFace.OWN[i].length;j++)if(mode[i]==CarAudioFace.OWN[i][j])v|=j+1<<2*i;return v;}
    /** After look(int). */
    static void own(int v){if(v<0||v>>2*CarAudioFace.DECKS!=0)v=0;for(int i=0;i<CarAudioFace.DECKS;i++){int k=v>>2*i&3;if(k>0&&k<=CarAudioFace.OWN[i].length)mode[i]=CarAudioFace.OWN[i][k-1];}}
    /** The car's app: panels are made on a worker thread. Else (phone, previews on a PC, tests) at once. */
    static volatile boolean async;
    /** The knob is there to turn: this car's app with VOLUME_KNOB on and the service answering (VehicleDash). Without it the decks' knobless arrangement. */
    boolean knob;
    /** The volume to show, 0-45, -1 VOL — (VehicleVolume.value). */
    int volume=-1;
    private final boolean sample=Example.on();   // the screen list's own copy: Example's track and bars, never the car's
    AmpSpectrum spectrum;
    final float[] bars=new float[AmpSpectrum.BANDS],caps=new float[AmpSpectrum.BANDS],db=new float[2];
    String[] labels;boolean barsOn,quiet,playing;
    final DeckMotion.Needle rms=new DeckMotion.Needle(),peak=new DeckMotion.Needle();
    float turn,progress;
    String title="",artist="",source="",time="--:--",volText="VOL —",volNumber="—",rmsText="— dB",peakText="— dB",rmsLong="RMS — dB",peakLong="PEAK — dB";
    private String track="";private long position=-1,movingUntil;
    private int volShown=-1,rmsShown=NO_DB,peakShown=NO_DB;private long second=Long.MIN_VALUE,last=-1;
    private static final int NO_DB=Integer.MIN_VALUE;
    int pressed=-1;long pressedUntil;private long lookUntil;
    static final int NONE=9;
    /** A track key: -1 previous, 0 play / pause, 1 next (VehicleDash.requestMedia after clusterTap), NONE. A volume key: +1 / -1, 0. */
    private static int cmd=NONE,vol;
    static int consume(){int k=cmd;cmd=NONE;return k;}
    static int consumeVolume(){int k=vol;vol=0;return k;}
    @Override boolean showsMusic(){return true;}
    @Override boolean ownsMediaToggle(){return true;}
    int session(){return playing?AmpSpectrum.session(source):0;}
    /** Something moves between two readings (VehicleDash.run): else a few frames a second do. */
    boolean moving(){return playing||barsOn||rms.value()!=0||peak.value()!=0||now<pressedUntil||now<lookUntil||!settled||volume>=0&&turn!=volume;}

    // ---- the panel on show and the one being made ----
    private CarAudioFace face,plan;private boolean settled;
    private final Object lock=new Object();
    private CarAudioFace made;private boolean busy;private int epoch;private long bad=-1;
    int bakes;   // tests
    /** The phone's own displays, the same for every deck (audio_show, this phone's, never sent): it has no sound to measure. */
    static final int[] PHONE={CarAudioFace.SONG,CarAudioFace.BARS,CarAudioFace.MIRROR,CarAudioFace.NEEDLE};
    static int phoneShow;static boolean showEdited;
    static int phoneFrom(int v){int d=v&7,k=v<0||v>>21!=0||d>=CarAudioFace.DECKS?0:v>>(3+3*d)&3;return k==0||k==3?0:1+(first(d)+k)%CarAudioFace.MODES;}
    private int show(){return phone?PHONE[phoneShow]:mode[deck];}
    /** The panel these choices want; the theme's accent counts only in the theme's light. */
    private long want(){
        themeLook();boolean en="en".equals(com.veloster.i18n.UiText.language()),k=sample?SettingsLayout.VOLUME_KNOB&&!phone:knob;
        long h=deck|show()<<3|(theme[deck]?128:0)|(Look.night?256:0)|(k?512:0)|(en?1024:0);
        return theme[deck]?h|(long)(thAcc&0xffffff)<<16:h;
    }
    private CarAudioFace make(long w){int d=(int)w&7,m=(int)w>>3&15;boolean n=(w&256)!=0,l=(w&128)!=0,e=(w&1024)!=0;return phone?new CarAudioPhone(w,d,m,n,l,e,this):new CarAudioFace(w,d,m,n,l,(w&512)!=0,e);}
    /** Has the wanted panel made if it is not; true when it is the one on show. The old one stays until then: one is kept. */
    boolean ready(){
        long w=want();
        synchronized(lock){
            if(made!=null){if(made.key==w&&made.fits(this)){if(face!=null)face.drop();face=made;}else made.drop();made=null;}
            if(face!=null&&face.key==w&&face.fits(this)){plan=null;return settled=true;}
            settled=bad==w;
            if(plan==null||plan.key!=w||!plan.fits(this))plan=make(w);
            if(busy||bad==w)return false;
            busy=true;
        }
        final CarAudioFace f=make(w);final int job=epoch;bakes++;
        if(!async){bake(f,job);return ready();}
        Thread t=new Thread("car-audio-panel"){@Override public void run(){
            android.os.Process.setThreadPriority(5);   // below the UI, not the background group: that one gets about 5 % of a busy head unit
            bake(f,job);}};
        t.setDaemon(true);t.start();return false;
    }
    private void bake(CarAudioFace f,int job){
        boolean ok=false;
        try{f.bake();ok=true;}catch(RuntimeException e){android.util.Log.w("VehicleDash","car audio panel",e);}
        catch(OutOfMemoryError e){android.util.Log.w("VehicleDash","car audio panel: no memory");}
        synchronized(lock){busy=false;if(ok&&job==epoch)made=f;else f.drop();if(!ok)bad=f.key;}
    }
    @Override void trim(){
        super.trim();
        synchronized(lock){epoch++;if(made!=null)made.drop();made=null;if(face!=null)face.drop();face=plan=null;bad=-1;settled=false;}
        spectrum=null;fall=recycle(fall);rows=0;rowAt=fallAt=-1;playing=barsOn=false;cmd=NONE;vol=0;last=-1;
    }
    /** Off the screen: the panel goes (VehicleDash.run). True when there was one. */
    boolean release(){if(face==null&&plan==null&&!busy&&made==null)return false;trim();return true;}
    /** The panel is there, or cannot be made (no memory). */
    boolean settled(){return settled;}
    CarAudioFace shown(){if(face==null&&plan==null)ready();return face!=null?face:plan;}
    /** The knob for a finger ({x, y, r}, y of the screen), or null. */
    int[] dial(){int[] d=knob?shown().dial:null;return d==null?null:new int[]{d[0],d[1]+52,d[2]};}

    private static final float[] BAR=new float[AmpSpectrum.BANDS];
    static{for(int i=0;i<BAR.length;i++){double x=i/31.;BAR[i]=(float)clamp((float)(.6*Math.exp(-Math.pow((x-.16)/.13,2))+.3*Math.exp(-Math.pow((x-.4)/.1,2))+.52*Math.exp(-Math.pow((x-.6)/.09,2))+.3*Math.exp(-Math.pow((x-.86)/.08,2))+.18+.07*Math.sin(i*2.3)),.05f,.95f);}}
    private static final String[] SAMPLE_HZ={"43","258","474","775","2k","5.3k","14k"};
    private void update(){
        float dt=last<0?-1:(now-last)/1000f;last=now;String[] l;
        if(sample){
            playing=true;title=t("노래 제목");artist=t("가수");source="Bluetooth";time="01:25";progress=.37f;volume=18;
            System.arraycopy(BAR,0,bars,0,bars.length);System.arraycopy(BAR,0,caps,0,caps.length);db[0]=-13.9f;db[1]=-4.6f;l=SAMPLE_HZ;
        }else{
            title=music==null||music.title.isEmpty()?t("재생 중인 곡 없음"):music.title;artist=music==null?"":music.artist;source=music==null?"":music.source;
            long pos=music==null?-1:music.positionMs,len=music==null?-1:music.durationMs,s=pos<0?-1:pos/1000;
            // as N앰프: with no play flag, a position that climbs; past the end of a length that is the track before's
            if(music==null||music.playState>=0||pos<position||!title.equals(track))movingUntil=0;
            else if(position>=0&&pos>position&&music.timeAgeMs>=0)movingUntil=now+1600-music.timeAgeMs;
            position=pos;track=title;
            playing=music!=null&&(music.playState==1||now<movingUntil)&&(len<=0||pos<len||pos>len&&music.playState==1&&"Bluetooth".equals(source));
            if(s!=second){second=s;time=s<0?"--:--":(s<600?"0":"")+MediaState.time(s*1000);}
            progress=music==null||!music.hasProgress()?0:clamp(music.progress(),0,1);
            l=spectrum!=null&&session()==spectrum.session?spectrum.copyDeck(bars,caps,db,now):null;
        }
        barsOn=l!=null;quiet=playing&&!barsOn&&!phone;   // the phone gets no sound to measure: an empty window, not a fault
        if(barsOn)labels=l;else{db[0]=db[1]=Float.NaN;java.util.Arrays.fill(bars,0);java.util.Arrays.fill(caps,0);}
        if(phone){car(dt);song();}   // one target a frame: a second follow() pulls the needles between the two
        else{rms.follow(playing?DeckMotion.Scale.RMS.level(db[0]):0,dt);peak.follow(playing?DeckMotion.Scale.PEAK.level(db[1]):0,dt);extra(dt);}
        int a=tenths(db[0]),b=tenths(db[1]);   // words only when their number changes
        if(a!=rmsShown){rmsShown=a;rmsText=decibel(a);rmsLong="RMS "+rmsText;}
        if(b!=peakShown){peakShown=b;peakText=decibel(b);peakLong="PEAK "+peakText;}
        if(volume!=volShown){if(volShown<0)turn=volume;volShown=volume;volNumber=volume<0?"—":Integer.toString(volume);volText="VOL "+volNumber;}
        if(volume<0)turn=0;else{turn=dt<0||dt>.3f?volume:turn+(volume-turn)*(1-(float)Math.exp(-dt/.056f));if(Math.abs(turn-volume)<.02f)turn=volume;}
    }
    // ---- the phone (CarAudioPhone): it hears no sound, so its window and needles show the car: rpm, the pedal's last seconds, boost
    static final int TRACE=32;static final long STEP=100;
    final float[] trace=new float[TRACE];private long traceAt;
    /** The car sends a boost: the second needle's; without one the throttle's. */
    boolean turbo;
    private void car(float dt){
        float b=v(Telemetry.BOOST),x=v(9);if(!Float.isNaN(b))turbo=true;
        if(sample)System.arraycopy(BAR,0,trace,0,TRACE);
        else if(traceAt==0||now-traceAt>TRACE*STEP||now<traceAt){java.util.Arrays.fill(trace,Float.isNaN(x)?0:clamp(x/100,0,1));traceAt=now;}
        else while(now-traceAt>=STEP){traceAt+=STEP;System.arraycopy(trace,1,trace,0,TRACE-1);trace[TRACE-1]=Float.isNaN(x)?0:clamp(x/100,0,1);}
        float r=v(0),second=turbo?b/boostTop():v(9)/100;
        rms.follow(Float.isNaN(r)?0:r/prof.maxRpm,dt);peak.follow(Float.isNaN(second)?0:second,dt);
    }
    // ---- 데크별 표시: kept only for the display that shows it, from the same reading the bars have
    static final int ROWS=11,FALLS=22,ROW_MS=70,FALL_MS=110;
    private final float[][] hist=new float[ROWS][AmpSpectrum.BANDS];private int head;int rows;private long rowAt=-1,fallAt=-1;
    /** z readings ago, 0 the newest. */
    float[] row(int z){return hist[(head+z)%ROWS];}
    final DeckMotion.Needle[] part={new DeckMotion.Needle(),new DeckMotion.Needle(),new DeckMotion.Needle()};
    float[] wave=new float[121];android.graphics.Bitmap fall;private final int[] fallPx=new int[32*FALLS];private int fallLamp;
    /** The peak on the RMS scale: a display with one printed scale. */
    final DeckMotion.Needle top=new DeckMotion.Needle();
    /** The song's words on the phone; "" not known. */
    String album="",length="",left="";private long lenAt=-1,leftAt=-1;
    private void song(){
        if(sample){album=t("앨범 이름");length="3:48";left="2:23";return;}
        long len=music==null||music.durationMs<=0?-1:music.durationMs/1000,rest=len<0||music.positionMs<0?-1:Math.max(0,len-music.positionMs/1000);
        album=music==null?"":music.album;
        if(len!=lenAt){lenAt=len;length=len<0?"":MediaState.time(len*1000);}if(rest!=leftAt){leftAt=rest;left=rest<0?"":MediaState.time(rest*1000);}
    }
    /** What the display shows, for the draw log (VehicleDash.drawStats). */
    static String logTag(int page){return page==ClusterPicker.page(ClusterPicker.CARAUDIO)?" audio "+deck+"/"+mode[deck]:"";}
    private void extra(float dt){
        int m=mode[deck];
        top.follow(playing?DeckMotion.Scale.RMS.level(db[1]):0,dt);
        if(m==CarAudioFace.TRIO||m==CarAudioFace.PILLAR||m==CarAudioFace.SEA)for(int k=0;k<3;k++){float v=0;for(int i=k==0?0:k==1?10:21,e=k==0?10:k==1?21:32;i<e;i++)v=Math.max(v,bars[i]);part[k].follow(playing?v:0,dt);}
        if(m==CarAudioFace.MESH){if(!barsOn){rows=0;rowAt=-1;return;}
            if(sample){for(int z=0;z<ROWS;z++)for(int i=0;i<32;i++)hist[z][i]=past(i,z);head=0;rows=ROWS;return;}
            if(rowAt<0||now-rowAt>=ROW_MS){rowAt=now;head=(head+ROWS-1)%ROWS;rows=Math.min(ROWS,rows+1);}System.arraycopy(bars,0,hist[head],0,32);}
        if(m==CarAudioFace.TRACE&&barsOn){if(sample)for(int i=0;i<wave.length;i++)wave[i]=(float)(.34*Math.sin(i/6.)+.2*Math.sin(i/2.1));else spectrum.copy(TMP,TMP2,wave,now);}
        if(m==CarAudioFace.FALL){if(!barsOn){fallAt=-1;if(fall!=null){java.util.Arrays.fill(fallPx,0);fall=recycle(fall);}return;}
            themeLook();int lamp=theme[deck]?thAcc:0xffff9a2e;
            if(sample)for(int z=0;z<FALLS;z++)for(int i=0;i<32;i++)fallPx[z*32+i]=glow(past(i,z),lamp);
            else{if(fallAt>=0&&now-fallAt<FALL_MS)return;
                fallAt=now;if(lamp!=fallLamp){fallLamp=lamp;java.util.Arrays.fill(fallPx,0);}System.arraycopy(fallPx,0,fallPx,32,32*(FALLS-1));for(int i=0;i<32;i++)fallPx[i]=glow(bars[i],lamp);}
            if(fall==null)fall=bitmap(32,FALLS);fall.setPixels(fallPx,0,32,0,0,32,FALLS);}
    }
    /** Example's band i, z readings ago. */
    private static float past(int i,int z){return clamp(BAR[i]*(float)(.78+.3*Math.sin(z*.9+i*.45)*Math.min(1,z)),.03f,.95f);}
    private static int glow(float v,int lamp){return v<.06f?0xff1c0f04:v>.82f?0xffffe9c4:v>.68f?mix(0xffffe9c4,lamp,(v-.68f)/.14f*.6f):mix(lamp,0xff1c0f04,(float)Math.pow(v/.68f,1.5));}
    private static final float[] TMP=new float[AmpSpectrum.BANDS],TMP2=new float[AmpSpectrum.BANDS];
    private static int tenths(float x){return Float.isNaN(x)?NO_DB:Float.isInfinite(x)?-9999:Math.round(x*10);}
    private static String decibel(int x){return x==NO_DB?"— dB":x==-9999?"−∞ dB":Fmt.f("%.1f dB",x/10f);}

    @Override protected void draw(Canvas c){
        update();
        if(!ready()&&!settled&&(face==null||!face.baked()))return;   // no panel yet: never one without its keys (VehicleDash keeps the screen before over it)
        c.save();c.translate(0,52);shown().live(c,this);c.restore();
        lookBanner(c,CarAudioFace.NAMES[deck],deck,CarAudioFace.DECKS,lookUntil);
    }
    @Override boolean lookStep(int dir){if(lookArmed(this,now))deck=stepped(deck,dir,CarAudioFace.DECKS);lookUntil=now+1800;return true;}
    @Override boolean tabAgain(){return lookStep(1);}   // as the 데크 key: driving, two taps
    @Override boolean control(float x,float y){return true;}   // the phone: a tap on the car's picture is its keys' only; beside it steps the deck
    @Override boolean tap(float x,float y){
        int k=shown().hit(x,y-52);if(k<0)return false;
        switch(k){
            case CarAudioFace.DISP:{if(phone){phoneShow=(phoneShow+1)%PHONE.length;showEdited=true;break;}int[] l=CarAudioFace.CYCLE[deck];int i=-1;for(int j=0;j<l.length;j++)if(l[j]==mode[deck])i=j;mode[deck]=l[(i+1)%l.length];break;}
            case CarAudioFace.LIGHT:theme[deck]=!theme[deck];break;
            case CarAudioFace.DECK:return lookStep(1);
            case CarAudioFace.UP:vol=1;break;case CarAudioFace.DOWN:vol=-1;break;
            default:cmd=k-CarAudioFace.PLAY;
        }
        pressed=k;pressedUntil=now+180;return true;
    }
    private static final String[] IDS={"music.prev","music.play","music.next","audio.disp","audio.light","audio.deck","vol.down","vol.up"};
    @Override void taps(Taps t){
        CarAudioFace f=shown();
        for(int k=0;k<IDS.length;k++){float[] q=f.box(k);if(q==null)continue;
            t.add(IDS[k],k>=CarAudioFace.DISP&&k<=CarAudioFace.DECK?CarAudioFace.label(k,f.en):"",k==CarAudioFace.PLAY?playing?"playing":"paused":k>=CarAudioFace.DOWN?volText:k==CarAudioFace.DECK?CarAudioFace.NAMES[deck]:"",q[0],q[1]+52,q[2],q[3]+52,Taps.TAP);}
        int[] d=dial();if(d!=null)t.add("vol.knob","",volText,d[0]-d[2],d[1]-d[2],d[0]+d[2],d[1]+d[2],Taps.TAP|Taps.SWIPE);
    }
}
