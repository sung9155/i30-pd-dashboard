package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.io.IOException;
import java.io.InputStream;

/** 카세트 (from upstream af19dfe3 · 348d43ee, laid out again from 5c06d2ac · 4fd923f5 · 8acd9603): the tape is printed in one of
 *  14 colours and 6 motifs picked from the album art (TapePalette · TapePrint) and follows the transport; the 32 bars and the
 *  two needles follow the music session (AmpCapture). A tap on the needles shows the pedal and the boost instead (owner
 *  12-23, carNeedles). An album change lifts the tape out and drops the next one in (설정 → 테이프 교체 움직임);
 *  another song of the album turns the side over (DeckMotion.selectTrack, owner 12-25).
 *  Its own tab tapped again: the next of six decks (owner 12-26), this one first; the other five are DeckFace's, whose lid opens
 *  for the exchange. Tape, transport and readings are the same for all. */
final class CassetteCluster extends ClusterKit {
    @Override boolean showsMusic(){return true;}   // the label is the track
    private static final int VF=0xff5effc0,VF_OFF=0xff0b2a20,INK=0xff1f3a8a,FACE=0xffefe3c2;
    private static final float LEFT=166,RIGHT=380,AXIS=199;
    final DeckMotion motion=new DeckMotion();
    /** The needles: false music (VU · PEAK), true accelerator pedal and boost. Kept as cassette_needles; the phone has no
     *  music signal, so there they are always the car's. */
    static boolean carNeedles;
    /** The deck, 0 the first one (DeckFace.NAMES). Kept above the needles' bit of cassette_needles, so that what was saved before
     *  the decks (0, 1) is the first deck with the same needles. The phone always shows the first: the others have no upright form. */
    private static int deck;
    static int deck(){return phone?0:deck;}
    static int look(){return (carNeedles?1:0)|deck<<1;}
    static void look(int v){if(v<0||v>>1>=DeckFace.COUNT)v=0;carNeedles=(v&1)!=0;deck=v>>1;}
    private static boolean carVu(){return carNeedles||phone;}
    /** 설정 → 화면 옵션 → 테이프 교체 움직임 (tape_motion, on by default). Off: the next tape is simply there, on side A. */
    public static volatile boolean tapeMotion=true;
    AmpSpectrum spectrum;
    final float[] bars=new float[AmpSpectrum.BANDS],caps=new float[AmpSpectrum.BANDS],db=new float[2];
    int session(){return motion.playing&&music!=null?AmpSpectrum.session(music.source):0;}
    private Bitmap shell,pocket,meter,key,display,rmsFace,peakFace,pedalFace,boostFace,panel;
    private float boostLimit;private int panelKeys=-1;private boolean loaded;
    private Bitmap tapeWindow;
    private Canvas tapeCanvas;
    private int leftSize,rightSize;
    final Paint coverPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Shader window=new LinearGradient(0,167,0,231,
        new int[]{0xb5000000,0x27ffe1c5,0x00ffffff,0x1bfcd3ad,0x91000000},
        new float[]{0,.22f,.52f,.78f,1},Shader.TileMode.CLAMP);

    // Source artwork (ClusterKit.ASSETS; none on the phone: the drawn fallback), shared by the meters and the keys.
    private void load(){
        loaded=true;
        if(shell==null)shell=read("tape");
        if(deck()>0){own();return;}   // the other decks need the tape alone
        if(pocket==null)pocket=read("well");
        if(key==null)key=read("key");
        if(display==null)display=read("display");
        if(meter==null)meter=read("vu");
    }
    private static Bitmap read(String name){
        android.content.res.AssetManager a=ASSETS;if(a==null)return null;
        try{
            InputStream stream=a.open("deck/"+name+("well".equals(name)?".jpg":".png"));
            // The tape shell keeps its translucent plastic and cut-outs; the rest is opaque (from upstream 5dae7c40).
            try{return "tape".equals(name)?BitmapFactory.decodeStream(stream):decodeOpaque(stream,false);}finally{stream.close();}
        }catch(IOException e){android.util.Log.w("Cassette","Cannot load "+name,e);return null;}
    }
    /** Lets go of the first deck's own pictures. */
    private void own(){
        pocket=recycle(pocket);meter=recycle(meter);key=recycle(key);display=recycle(display);
        panel=recycle(panel);rmsFace=recycle(rmsFace);peakFace=recycle(peakFace);pedalFace=recycle(pedalFace);boostFace=recycle(boostFace);
    }
    // ---- the other decks: the face on show and the one being made (as CarAudioCluster)
    private DeckFace face,made;private boolean baking;private int epoch,drawn;private long bad=-1,lookUntil;private final Object faceLock=new Object();
    private final boolean sample=Example.on();   // the screen list's own copy
    private int[] deckKeys(){return sample?ALL:keys();}
    private long want(){return deck()|(carVu()?8:0)|(Look.night?16:0)|("en".equals(com.veloster.i18n.UiText.language())?32:0)|(long)deckKeys().length<<6|(long)Math.round(boostTop()*2)<<10;}
    /** Has the picked deck's face made if it is not (in the car on a worker thread); true when it is the one on show. The old one stays until then. */
    boolean ready(){
        if(deck()==0)return true;
        final long w=want();final DeckFace f;final int job;
        synchronized(faceLock){
            if(made!=null){if(made.key==w){if(face!=null)face.drop();face=made;}else made.drop();made=null;}
            if(face!=null&&face.key==w||bad==w)return true;
            if(baking)return false;
            baking=true;job=epoch;f=new DeckFace(w,deck(),carVu(),Look.night,deckKeys(),boostTop());
        }
        if(!CarAudioCluster.async){bake(f,job);return ready();}
        Thread t=new Thread("cassette-deck"){@Override public void run(){android.os.Process.setThreadPriority(5);bake(f,job);}};   // below the UI, not the background group (CarAudioCluster)
        t.setDaemon(true);t.start();return false;
    }
    private void bake(DeckFace f,int job){
        boolean ok=false;
        try{f.bake();ok=true;}catch(RuntimeException e){android.util.Log.w("VehicleDash","cassette deck",e);}
        catch(OutOfMemoryError e){android.util.Log.w("VehicleDash","cassette deck: no memory");}
        synchronized(faceLock){baking=false;if(ok&&job==epoch)made=f;else f.drop();if(!ok)bad=f.key;}
    }
    private void dropFaces(){synchronized(faceLock){epoch++;if(made!=null)made.drop();if(face!=null)face.drop();made=face=null;bad=-1;}}
    @Override boolean tabAgain(){if(lookArmed(this,now))deck=stepped(deck,1,DeckFace.COUNT);lookUntil=now+1800;return true;}   // driving: two taps
    @Override void trim(){
        super.trim();
        own();dropFaces();shell=recycle(shell);spectrum=null;loaded=false;
        tapeCanvas=null;tapeWindow=recycle(tapeWindow);
        printed=recycle(printed);palette=null;tapeArt=sampled=null;music=mounted=target=null;tapeAlbum=tapeTag="";settled=false;
        stage=SEATED_TAPE;lift=0;coverLoading=false;motion.reset();
    }
    /** 카세트 찰칵 소리 switch (설정 → 사운드). The click fires only when a key is pressed on screen — never on play/track
     *  changes coming from the phone (those arrive as 재생 중인 곡 없음 then the new track, which clicked twice and grated). */
    static volatile boolean clickSound=true;
    static volatile int cue;      // ShiftBeep.LATCH/UP/TAP, set by a key press; VehicleDash plays and clears it
    static volatile int keyCmd;   // the media command a pressed key asks VehicleDash to send: -1 prev, 1 next, 2/5 playback toggle
    static int consumeKeyCmd(){int k=keyCmd;keyCmd=0;return k;}
    /** 테이프 소리 (TapeSound): ShiftBeep.TAPE_OUT / TAPE_IN when the tape starts out or in (the first deck, which has no lid: PLAIN_*). VehicleDash plays and clears it. */
    static volatile int tapeCue;
    static volatile boolean tapeSound;   // its switch (tape_sound, 알림음), off by default
    private void cueTape(int k){if(!sample)tapeCue=deck()>0?k:k+ShiftBeep.PLAIN;}
    long tapUntil;int tapKey=-1;
    // The decoder owns tapeArt. We own only the cached print, never the cover itself.
    private Bitmap tapeArt,printed;
    TapePalette palette;
    private static final int SEATED_TAPE=0,UP=1,EMPTY=2,DOWN=3;
    private static final long RAISE_MS=320,EMPTY_MS=240;
    /** The other decks: the lid too, and DeckFace eases each part itself. The sounds are cut to these (TapeSound). */
    private static final float LID_UP_MS=960,LID_DOWN_MS=1040;
    private int stage;
    private long stageAt,trackAt;
    private float lift,liftFrom,mountedPack;
    private String tapeAlbum="";   // the mounted tape's album, the last one a song of it named
    private String tapeTag="";   // and as the phone names it over AVRCP (BT)
    boolean coverLoading;
    MediaState.Snapshot mounted;private MediaState.Snapshot target;
    private Bitmap sampled;
    private final int[] swatch=new int[32*32],mountedPixels=new int[32*32];

    /** Something here moves between two readings (VehicleDash.run): else a few frames a second do. */
    boolean moving(){return carVu()||motion.playing||motion.reversing()||stage!=SEATED_TAPE||scrolling||now<tapUntil||mounted!=target||!motion.musicAtRest()||deck()>0&&(baking||now<lookUntil);}
    private boolean scrolling;

    @Override protected void draw(Canvas c){
        scrolling=false;
        if(drawn!=deck()){drawn=deck();loaded=false;if(drawn==0)dropFaces();}
        if(!loaded)load();
        motion.scaleTop=drawn>0?boostTop():0;
        boolean known=music!=null&&music.hasProgress();
        boolean has=music!=null&&(!music.title.isEmpty()||music.positionMs>=0||music.playState==1);
        coverLoading=has&&music.hasArt&&artwork==null;
        updateTape(has?music:null);
        float entryLift=DeckMotion.insertionLift(entryPhase*DashMotion.ENTRY_MS);
        float pedal=v(9),boost=v(Telemetry.BOOST);
        if(st!=null)motion.includePeak(st.maxBoost);
        motion.update(now,has?music:null,Float.isNaN(pedal)?0:pedal/100,Float.isNaN(boost)?BoostCluster.LO:boost,entryLift==0&&stage==SEATED_TAPE&&(mounted==music||motion.reversing()));
        String[] scale=spectrum!=null&&session()==spectrum.session?spectrum.copyDeck(bars,caps,db,now):null;
        if(scale==null)db[0]=db[1]=Float.NaN;
        motion.levels(db[0],db[1]);
        if(drawn>0){
            ready();
            if(face==null)fill(c,0,52,800,480,0xff101113);else{scrolling|=drawn==DeckFace.BOOM;face.show(c,this,scale,has,known,Math.max(entryLift,lift));}
            lookBanner(c,DeckFace.NAMES[drawn],drawn,DeckFace.COUNT,lookUntil);return;
        }
        int[] ks=keys();
        if(stale(panel,800,428)||panelKeys!=ks.length){panel=recycle(panel);panel=faceplate(ks);panelKeys=ks.length;}
        put(c,panel,0,52,800,428);
        cartridge(c,Math.max(entryLift,lift));
        int pressed=motion.playing?1:has&&music.playState==0&&(!known||music.progress()<1)?4:-1;
        for(int j=0;j<ks.length;j++)key(c,ks[j],kx(ks.length,j),ks[j]==pressed||ks[j]==tapKey&&now<tapUntil);
        if(carVu()){
            float top=motion.boostRange();
            if(boostLimit!=top){boostFace=recycle(boostFace);boostLimit=top;}
            if(meter!=null&&pedalFace==null)pedalFace=dial(PEDAL);
            if(meter!=null&&boostFace==null)boostFace=dial(BOOST);
            vu(c,416,pedalFace,PEDAL,motion.throttle.value(),"%",t("가속 페달"),fmt("%.0f",pedal)+" %",pedal/100>=DeckMotion.RED_FRACTION);
            vu(c,602,boostFace,BOOST,motion.boost.value(),"bar",t("부스트"),fmt("%.2f",boost)+" bar",BoostCluster.scale(boost,top)>=DeckMotion.RED_FRACTION);
        }else{
            if(meter!=null&&rmsFace==null)rmsFace=dial(RMS);
            if(meter!=null&&peakFace==null)peakFace=dial(PEAK);
            vu(c,416,rmsFace,RMS,motion.rms.value(),"VU","RMS",decibel(db[0]),DeckMotion.Scale.RMS.hot(db[0]));
            vu(c,602,peakFace,PEAK,motion.peak.value(),"PEAK","HOLD",decibel(db[1]),DeckMotion.Scale.PEAK.hot(db[1]));
        }
        if(phone){engine(c);c.save();c.translate(0,ey);}else analyzer(c,scale);
        counter(c,has,known);
        if(phone)c.restore();
        lookBanner(c,DeckFace.NAMES[0],0,DeckFace.COUNT,lookUntil);
    }
    static String decibel(float x){return Float.isNaN(x)?"— dB":Float.isInfinite(x)?"−∞ dB":Fmt.f("%.1f dB",x);}

    void drawTape(Canvas c){
        if(shell!=null)blit(c,printed!=null?printed:shell,0,0,480,282,34,67,514,349);
        else{
            round(c,34,67,514,349,12,0xff503c2d);
            round(c,56,89,491,271,18,FACE);
            fill(c,60,89,487,110,0xffd9542b);
            round(c,126,162,421,236,36,0xff221d1a);
            if(phone){path.reset();path.moveTo(122,349);path.lineTo(140,288);path.lineTo(408,288);path.lineTo(426,349);path.close();poly(c,0xff5e4837);   // no photo there: the raised foot with its holes, the four screws
            line(c,140,288,408,288,2,0xff74594a);
            for(int i=0;i<2;i++){dot(c,186+176*i,322,8,0xff17100b);round(c,232+70*i,316,246+70*i,330,2,0xff17100b);
                for(int j=0;j<2;j++){dot(c,46+456*i,79+252*j,5,0xff2e2119);line(c,43+456*i,76+252*j,49+456*i,82+252*j,1.5f,0xff6b5240);}}}
        }
        label(c,mounted);
        reels(c,mounted!=null&&mounted.hasProgress(),mounted==music||motion.reversing()?motion.rightPack:mountedPack);
    }

    private static final int KEY_X=26,KEY_STEP=75,KEY_WIDTH=68;
    private static final int SILVER=0xffdeddd6,AMBER=0xffffba59;
    private static final String[] KEYS={"PREV","PLAY","NEXT","STOP","PAUSE"};
    // Cache the brushed metal, trim, lettering and recessed display in one opaque layer.
    private static final int[] ALL={0,1,2,3,4},STEP={0,2},NONE={};
    /** The keys the track's source takes (MediaState.keys): all five; ◀◀ ▶▶ alone where it cannot pause (CarPlay); none. */
    private int[] keys(){int n=phone?0:MediaState.keys(music);return n==3?ALL:n==2?STEP:NONE;}
    /** The j-th of n keys shown, centred on the five's row. */
    private static float kx(int n,int j){return KEY_X+(5-n)*KEY_STEP/2f+j*KEY_STEP;}
    private Bitmap faceplate(int[] ks){
        Bitmap plate=sheet(800,428,true);
        Canvas c=on(plate);
        c.translate(0,-52);
        p.setShader(new LinearGradient(0,52,0,480,new int[]{0xff525454,0xff323436,0xff222326,0xff38393b,0xff202123},
                new float[]{0,.17f,.59f,.77f,1},Shader.TileMode.CLAMP));
        fill(c,0,52,800,480,0xffffffff);p.setShader(null);
        for(int y=54;y<477;y+=2)fill(c,0,y,800,y+1,y%6==0?0x07ffffff:0x10000000);
        line(c,0,53,800,53,2,0xff888b8b);
        line(c,0,477,800,477,2,0xff101112);
        int seam=pocket==null?65:325;
        line(c,406,seam,406,465,1,0xff131517);
        line(c,407,seam,407,465,1,0xff555759);
        well(c);
        for(int j=0;j<ks.length;j++)
            bold(c,KEYS[ks[j]],kx(ks.length,j)+KEY_WIDTH/2,339,13,SILVER,Paint.Align.CENTER);
        round(c,18,345,401,459,6,0xff646465);
        round(c,18,344,401,457,6,0xff101113);
        round(c,21,347,398,454,5,0xff050506);
        round(c,414,70,784,202,5,0xff6b6b69);
        round(c,414,69,784,200,5,0xff090908);
        if(phone)return plate;   // engine()
        if(display!=null)blit(c,display,0,0,244,158,414,208,784,461);
        else round(c,414,208,784,461,6,0xff06100c);
        bold(c,"SPECTRUM ANALYZER",440,241,13,0xfface5d4,Paint.Align.LEFT);
        bold(c,"32 BAND  /  Hz",758,241,12,0xfface5d4,Paint.Align.RIGHT);
        line(c,440,352,758,352,1,0xff285043);
        return plate;
    }

    /** The pocket, baked into the panel (from upstream 576937e8, dimmed: owner 12-24): cut in pieces round the tape's
     *  360 x 211.5, so the lamp, the side guides, the head and the rollers stay in sight with a tape in. */
    private void well(Canvas c){
        if(pocket==null){   // the phone has no photo to show round the tape: a narrow bezel
            round(c,17,70,401,308,7,0xff676969);
            round(c,17,69,401,306,7,0xff111214);
            outline(c,22,74,396,300,5,2,0xff020303);
            round(c,23,75,395,299,5,0xff090807);
            line(c,34,302,384,302,1,0xff373837);
            return;
        }
        round(c,8,55,411,324,6,0xff676969);
        round(c,8,55,411,322,6,0xff111214);
        int[] sx={0,52,120,360,428,480},dx={12,36,116,305,383,407};
        int[] sy={0,28,89,166,218},dy={59,81,149,209,267};
        for(int y=0;y<sy.length-1;y++)for(int x=0;x<sx.length-1;x++)
            blit(c,pocket,sx[x],sy[y],sx[x+1]-sx[x],sy[y+1]-sy[y],dx[x],dy[y],dx[x+1],dy[y+1]);
        // One middle strip, so both pinch rollers keep their shape.
        blit(c,pocket,0,218,52,64,12,267,36,320);
        blit(c,pocket,52,218,376,64,36,267,383,320);
        blit(c,pocket,428,218,52,64,383,267,407,320);
        fill(c,12,59,407,320,0x70090807);
    }
    /** The tape, its insertion travel and both reels in the shell's native coordinates, over the baked pocket. */
    private void cartridge(Canvas c,float raised){
        float drop=-298*raised;
        if(drop<=-292)return;
        c.save();
        c.clipRect(23,pocket==null?77:81,395,301);
        c.translate(5,31);
        c.scale(.75f,.75f);
        c.translate(0,drop);
        fill(c,42,346,506,356,0x44000000);   // its shadow under the leading edge
        fill(c,42,346,506,352,0x66000000);
        drawTape(c);
        c.restore();
    }

    private void counter(Canvas c,boolean has,boolean known){
        boolean end=known&&music.positionMs>=music.durationMs;
        boolean paused=has&&music.playState==0&&!end;
        int light=motion.playing?VF:AMBER;
        String status=motion.playing?"PLAY":end?"END":paused?"PAUSE":has?"READY":"STOP";
        if(motion.playing){
            path.reset();float tail=motion.sideB?452:441;
            path.moveTo(tail,361);path.lineTo(893-tail,368);path.lineTo(tail,375);path.close();poly(c,VF);
        }else if(paused){
            fill(c,441,362,445,374,light);fill(c,448,362,452,374,light);
        }else fill(c,441,363,452,374,light);
        bold(c,status,459,374,15,light,Paint.Align.LEFT);
        String source=music==null||music.source.isEmpty()?"TAPE":music.source;
        // The outgoing shell keeps its print. Its artwork must not appear on the new counter.
        Bitmap currentArt=coverLoading?null:mounted==music?tapeArt:motion.reversing()?artwork:null;
        boolean cover=currentArt!=null;
        float right=cover?666:758;
        float sourceSize=15;
        if(has&&stage==SEATED_TAPE){
            bold(c,motion.sideB?"SIDE B":"SIDE A",544,374,13,AMBER,Paint.Align.CENTER);
            sourceSize=Math.min(15,15*(right-573)/Math.max(1,width(source,15,Typeface.DEFAULT_BOLD)));   // Android Auto beside a cover
        }
        bold(c,source,right,374,sourceSize,0xffa0dace,Paint.Align.RIGHT);
        if(currentArt!=null){
            float scale=78f/Math.max(currentArt.getWidth(),currentArt.getHeight());
            float hw=currentArt.getWidth()*scale/2,hh=currentArt.getHeight()*scale/2;
            r.set(719-hw,400-hh,719+hw,400+hh);
            c.drawBitmap(currentArt,null,r,coverPaint);
            outline(c,719-hw,400-hh,719+hw,400+hh,0,1,0x66ffe5b4);
        }
        // Keep the last received position visible, including during a pause.
        long pos=known?Math.min(music.positionMs,music.durationMs):has?music.positionMs:-1;
        String elapsed=pos<0?"--:--":mmss(pos);
        float height=Math.min(38,(cover?127:180)/(elapsed.length()*.67f-.65f));
        segGlow=2;
        seg7(c,elapsed,440,403-height/2,height,VF,VF_OFF,true);
        segGlow=0;
        bold(c,"REMAIN",right,396,12,AMBER,Paint.Align.RIGHT);
        String remaining=known?"-"+MediaState.time(music.durationMs-pos/1000*1000):"--:--";
        float size=Math.min(21,21*(cover?85:120)/Math.max(1,width(remaining,21,Typeface.DEFAULT_BOLD)));
        bold(c,remaining,right,421,size,AMBER,Paint.Align.RIGHT);
        int segments=cover?32:40;
        int lit=known?(int)(motion.wound*segments):0;
        float step=(right-438)/segments;
        for(int i=0;i<segments;i++){
            float x=440+i*step;
            fill(c,x,431,x+step-2,439,i<lit?VF:0xff17332b);
        }
    }
    private void label(Canvas c,MediaState.Snapshot track){
        boolean has=track!=null;
        int ink=palette==null?INK:palette.ink;
        bold(c,motion.sideB?"B":"A",74,105,16,0xffffffff,Paint.Align.LEFT);
        bold(c,"C-60  ·  TYPE II",474,104,12,0xffffffff,Paint.Align.RIGHT);
        float tx=73;
        String title=has?(track.title.isEmpty()?track.source:track.title):t("재생 중인 곡 없음");
        inscription(c,title,tx,476,145,30,Typeface.DEFAULT_BOLD,ink);
        fill(c,tx,154,475,155,0x55000000|(ink&0xffffff));
        float limit=474;
        if(has&&track.durationMs>0){
            String time=MediaState.time(track.durationMs);
            text(c,time,474,259,19,ink,Paint.Align.RIGHT,Typeface.DEFAULT);
            limit-=width(time,19,Typeface.DEFAULT)+12;
        }
        if(has&&!track.artist.isEmpty())inscription(c,track.artist,73,limit,259,19,Typeface.DEFAULT,ink);
    }
    private void inscription(Canvas c,String s,float start,float end,float y,float size,Typeface face,int ink){
        float w=width(s,size,face);
        if(w<=end-start){text(c,s,start,y,size,ink,Paint.Align.LEFT,face);return;}
        scrolling=true;
        float period=w+42,offset=(float)((now*.04)%period);
        c.save();c.clipRect(start,y-size-3,end,y+size*.32f);
        text(c,s,start-offset,y,size,ink,Paint.Align.LEFT,face);
        text(c,s,start-offset+period,y,size,ink,Paint.Align.LEFT,face);
        c.restore();
    }
    static final int NEEDLES_L=410,NEEDLES_T=66,NEEDLES_R=788,NEEDLES_B=204;
    @Override void taps(Taps t){String[] k={"rewind","play","fast forward","stop","pause"};int[] ks=keys();
        if(deck()>0){
            for(int j=0;j<ks.length;j++){float[] q=DeckFace.keyBox(deck(),ks.length,j);t.add("cassette.key"+ks[j],k[ks[j]]+" (sound: no test)","",q[0],q[1]+52,q[2],q[3]+52,Taps.TAP);}
            for(int[] q:DeckFace.NEEDLES[deck()])t.add("cassette.needles","music / pedal and boost",carNeedles?"car":"music",q[0],q[1]+52,q[2],q[3]+52,Taps.TAP);return;}
        for(int j=0;j<ks.length;j++){int i=ks[j];float x=kx(ks.length,j);t.add("cassette.key"+i,k[i]+" (sound: no test)","",x,364,x+KEY_WIDTH,449,Taps.TAP);}
        if(!phone)t.add("cassette.needles","music / pedal and boost",carNeedles?"car":"music",NEEDLES_L,NEEDLES_T,NEEDLES_R,NEEDLES_B,Taps.TAP);}
    /** A key press drives the media (VehicleDash reads keyCmd) and makes the only click; the needles change what they read. */
    @Override boolean tap(float x,float y){
        if(deck()>0){int k=DeckFace.hit(deck(),keys(),x,y-52);if(k==DeckFace.NEEDLE_TAP)carNeedles=!carNeedles;else if(k>=0)press(k);return k>=0;}
        if(!phone&&x>=NEEDLES_L&&x<=NEEDLES_R&&y>=NEEDLES_T&&y<=NEEDLES_B){carNeedles=!carNeedles;return true;}
        if(y<364||y>449)return false;
        int[] ks=keys();
        for(int j=0;j<ks.length;j++){int i=ks[j];float kx=kx(ks.length,j);if(x>=kx&&x<=kx+KEY_WIDTH){press(i);return true;}}
        return false;
    }
    private void press(int i){
        tapKey=i;tapUntil=now+180;
        cue=(i==0||i==2)?ShiftBeep.TAP:ShiftBeep.LATCH;   // ◀◀/▶▶ spring back, ▶/■/❚❚ latch
        keyCmd=i==0?-1:i==2?1:i==1?2:5;   // VehicleDash routes the three transport keys through requestMedia(0)
    }
    private static boolean sameTrack(MediaState.Snapshot a,MediaState.Snapshot b){
        return a==b||a!=null&&b!=null&&a.source.equals(b.source)&&a.title.equals(b.title)
                &&a.album.equalsIgnoreCase(b.album);
    }

    // ---- Bluetooth: the stock app finds the cover on the internet, 3.0-5.2 s after the title (car logs), and sends no album.
    /** The longest a BT song waits for something to tell its album by. */
    static final long BT_WAIT_MS=5500;
    private long songAt;   // the BT song on since
    private boolean settled;   // and its one move is decided
    private static final int WAIT=0,SIDE=1,TAPE=2;
    /** The same BT song: a restart of the widget may leave the artist out for a moment. */
    private static boolean sameSong(MediaState.Snapshot a,MediaState.Snapshot b){
        return a!=null&&b!=null&&a.source.equals(b.source)&&a.title.equals(b.title)
            &&(a.artist.isEmpty()||b.artist.isEmpty()||a.artist.equals(b.artist));
    }
    /** What the tape in the deck does for a new BT song, by the best there is: the album over AVRCP, the phone app's (each only against
     *  its own kind: the two name one record differently), the cover. Nothing in BT_WAIT_MS: the side. A cover being read is waited for. */
    private int decide(MediaState.Snapshot track,Bitmap art){
        int what;String by;
        if(!tapeTag.isEmpty()&&!track.tag.isEmpty()){what=tapeTag.equalsIgnoreCase(track.tag)?SIDE:TAPE;by="album";}
        else if(track.tagRead==MediaState.TAG_READING&&now-songAt<BT_WAIT_MS)return WAIT;
        else if(!tapeAlbum.isEmpty()&&!track.album.isEmpty()){what=tapeAlbum.equalsIgnoreCase(track.album)?SIDE:TAPE;by="phone app album";}
        else if(art!=null){what=tapeArt!=null&&sameCover(art)?SIDE:TAPE;by=tapeArt!=null?"cover":"first cover";}
        else if(coverLoading||now-songAt<BT_WAIT_MS)return WAIT;
        else{what=SIDE;by="nothing came";}
        if(!sample)android.util.Log.i("VehicleDash","Cassette BT: "+(what==TAPE?"new tape":"side")+" by "+by+" after "+(now-songAt)+" ms, album "+MediaState.TAG[track.tagRead]);
        return what;
    }

    // Widget metadata and artwork may arrive in separate broadcasts. The old print, track
    // label and winding stay together until the whole cassette has cleared the opening.
    private void updateTape(MediaState.Snapshot track){
        if(!sameTrack(target,track)){
            trackAt=now;
            if(mounted==target)mountedPack=motion.rightPack;
        }
        if(!sameSong(target,track)){songAt=now;settled=false;}
        target=track;
        Bitmap art=track==null||coverLoading?null:artwork;
        if(track==null||track.title.isEmpty()){
            // Some phones briefly clear the widget between tracks.
            if(mounted!=null&&now-trackAt<800)return;
            stage=SEATED_TAPE;lift=0;newTape();mounted=track;selectTape(null);
            return;
        }
        // The same song, its album named only now: news for a tape without a cover; with one, the covers told already.
        boolean same=mounted!=null&&mounted.source.equals(track.source)&&mounted.title.equals(track.title);
        boolean late=same&&mounted.album.isEmpty()&&tapeArt!=null;
        boolean bt="Bluetooth".equals(track.source);if(bt)same=sameSong(mounted,track);
        boolean named=bt?mounted!=null&&(!tapeTag.isEmpty()&&!track.tag.isEmpty()||!tapeAlbum.isEmpty()&&!track.album.isEmpty())
            :mounted!=null&&!tapeAlbum.isEmpty()&&!track.album.isEmpty()&&!late;
        boolean changed=!sameTrack(mounted,track);
        boolean requested=track.artworkBytes!=null||!track.artworkUri.isEmpty();
        // A finished decode with no image selects plain stock.
        // A source that sends no art fields at all must still work. Never time out a decode.
        boolean ready=art!=null||!coverLoading&&(requested);
        boolean bare=!coverLoading&&!requested&&now-trackAt>=2500,untagged=!named&&bare;
        if(stage==DOWN){
            lift=deck()>0?Math.max(0,1-(now-stageAt)/LID_DOWN_MS):DeckMotion.insertionLift(now-stageAt);
            if(lift==0)stage=SEATED_TAPE;
        }
        if(!tapeMotion){stage=SEATED_TAPE;lift=0;}
        if(stage!=UP&&stage!=EMPTY&&mounted!=null&&!mounted.title.isEmpty()){
            boolean different=named&&!tapeAlbum.equalsIgnoreCase(track.album);
            if(bt){   // one move a song: what comes later only names or prints the tape
                different=false;
                if(!same&&!settled){int d=decide(track,art);if(d==WAIT)return;settled=true;different=d==TAPE;}
            }else if(changed&&!named&&tapeArt!=null){
                if(!ready&&!untagged)return; // No album tag. Compare the decoded covers, never their reused URIs.
                different=art!=null&&!sameCover(art);
            }
            if(different&&!tapeMotion)newTape();
            else if(different){
                motion.cancelReverse();
                stage=UP;
                liftFrom=lift;stageAt=now;cueTape(ShiftBeep.TAPE_OUT);
            }else if(stage==SEATED_TAPE&&!motion.selectTrack(now,!same,mountedPack))return;
        }
        if(stage==UP){
            boolean lid=deck()>0;float f=Math.min(1,(now-stageAt)/(lid?LID_UP_MS:RAISE_MS));
            lift=liftFrom+(1-liftFrom)*(lid?f:f*f*(3-2*f));
            if(f<1)return;
            stage=EMPTY;stageAt=now;
        }
        if(stage==EMPTY){
            if(!ready&&!bare||now-stageAt<EMPTY_MS||now-trackAt<180)return;
            stage=DOWN;stageAt=now;cueTape(ShiftBeep.TAPE_IN);newTape();selectTape(art);
        }
        mounted=track;
        if(!track.album.isEmpty())tapeAlbum=track.album;
        if(!track.tag.isEmpty())tapeTag=track.tag;
        if(ready||untagged)selectTape(art);
    }

    private void newTape(){motion.newTape();tapeAlbum=tapeTag="";}

    private void sample(Bitmap art){
        if(sampled==art)return;
        Bitmap small=Bitmap.createScaledBitmap(art,32,32,true);
        try{small.getPixels(swatch,0,32,0,0,32,32);}
        finally{if(small!=art)small.recycle();}
        sampled=art;
    }
    private boolean sameCover(Bitmap art){
        if(art==tapeArt)return true;
        sample(art);
        // Tolerate small JPEG/scale differences without grouping covers by dominant colour.
        int error=0;
        for(int i=0;i<swatch.length;i++){
            int a=swatch[i],b=mountedPixels[i];
            for(int shift=0;shift<=16;shift+=8)error+=Math.abs((a>>shift&255)-(b>>shift&255));
        }
        return error<=swatch.length*3*4;
    }
    private void selectTape(Bitmap art){
        if(tapeArt==art)return;
        tapeArt=art;
        TapePalette next=null;
        if(art!=null){
            sample(art);
            System.arraycopy(swatch,0,mountedPixels,0,swatch.length);
            if(shell!=null)next=TapePalette.choose(swatch);
        }else sampled=null;
        if(next==null){
            printed=recycle(printed);
            palette=null;
        }else if(!next.samePrint(palette)){
            if(printed==null)printed=bitmap(480,282);
            else printed.eraseColor(0);
            new TapePrint(printed,shell,next);
            palette=next;
        }
    }

    private void reels(Canvas c,boolean known,float wound){
        // Android 4.2 rasterises each different circle at full diameter even behind a small clip.
        // Cache just the 150 x 64 window, rounding the tape radii to half a pixel. The marker and
        // both rotating spindles still follow the unrounded motion on every frame.
        int left=Math.round(DeckMotion.radius(1-wound)*2),right=Math.round(DeckMotion.radius(wound)*2);
        if(tapeWindow==null){
            tapeWindow=opaqueBitmap(150,64);
            tapeCanvas=new Canvas(tapeWindow);
            tapeCanvas.translate(-198,-167);
            leftSize=rightSize=-1;
        }
        if(left!=leftSize||right!=rightSize){
            paintWindow(tapeCanvas,left*.5f,right*.5f);
            leftSize=left;rightSize=right;
        }
        r.set(198,167,348,231);
        c.drawBitmap(tapeWindow,null,r,coverPaint);
        if(known)line(c,223+100*wound,191,223+100*wound,209,3,palette==null?0xffff723a:palette.marker);
        hub(c,LEFT,motion.leftAngle);hub(c,RIGHT,motion.rightAngle);
    }
    private void paintWindow(Canvas c,float left,float right){
        fill(c,198,167,348,231,0xff181412);
        winding(c,LEFT,left);
        winding(c,RIGHT,right);
        p.setShader(window);
        fill(c,198,167,348,231,0xffffffff);
        p.setShader(null);
        for(int i=0;i<=10;i++){
            float x=223+10*i;
            line(c,x,195,x,i%5==0?206:202,1.5f,0xcaffedd3);
        }
    }
    private void winding(Canvas c,float x,float radius){
        dot(c,x,AXIS,radius,0xff5a3829);
        for(float a=radius-4;a>34;a-=5)ring(c,x,AXIS,a,1,0x6023110a);
        ring(c,x,AXIS,radius-1,1,0xffbc8864);
        ring(c,x,AXIS,radius+1,2,0xff0f0d0b);
    }
    private void hub(Canvas c,float x,float angle){
        if(shell==null)dot(c,x,AXIS,29,0xffede1ce);
        dot(c,x,AXIS,22,0xff181513);
        ring(c,x,AXIS,22,1,0xff796a59);
        dot(c,x,AXIS,17,0xff403934);
        dot(c,x,AXIS,12,0xff171615);
        ring(c,x,AXIS,12,1,0xff877867);
        dot(c,x,AXIS,5,0xff302d2b);
        c.save();c.rotate(angle,x,AXIS);
        dot(c,x,AXIS-25,2,0xff524237);
        for(int i=0;i<6;i++){
            round(c,x-4,AXIS-23,x+4,AXIS-13,1.6f,0xffaa9980);
            round(c,x-3.5f,AXIS-23,x+3.5f,AXIS-15,1.6f,0xfffff3d6);
            c.rotate(60,x,AXIS);
        }
        c.restore();
    }

    private void key(Canvas c,int index,float x,boolean down){
        float y=364+(down?5:0),cx=x+KEY_WIDTH/2f,cy=y+39;
        if(key!=null)blit(c,key,0,0,78,72,x,y,x+KEY_WIDTH,449);
        else round(c,x,y,x+KEY_WIDTH,449,6,0xffd4cdbd);
        if(down){
            round(c,x+2,y+2,x+KEY_WIDTH-2,444,5,0x66ff850f);
            round(c,cx-18,351,cx+18,360,3,0x354df5a7);
        }
        round(c,cx-14,353,cx+14,358,1,down?0xff63ffb8:0xff343632);
        if(index==0||index==2){
            float dx=index==0?-6:6;
            triangle(c,cx-dx,cy,dx,9);triangle(c,cx+dx,cy,dx,9);
        }else if(index==1)triangle(c,cx+1,cy,9,11);
        else if(index==3)round(c,cx-9,cy-9,cx+9,cy+9,1.3f,0xff221e1a);
        else{
            round(c,cx-8,cy-10,cx-2,cy+10,1,0xff221e1a);
            round(c,cx+2,cy-10,cx+8,cy+10,1,0xff221e1a);
        }
    }
    private void triangle(Canvas c,float x,float y,float dx,float h){
        path.reset();path.moveTo(x-dx,y-h);path.lineTo(x+dx,y);path.lineTo(x-dx,y+h);path.close();
        poly(c,0xff221e1a);
    }

    private static final int BLACK=0xff352314,RED=0xffb2231b;
    private static final float CX=90,CY=113,RAD=59,SWEEP=126;
    private static float angle(float fraction){return (fraction-.5f)*SWEEP;}
    private void analyzer(Canvas c,String[] scale){
        boolean live=scale!=null;
        for(int i=0;i<AmpSpectrum.BANDS;i++){
            float x=440+10*i;
            int lit=live?Math.round(16*bars[i]):0,cap=live?Math.round(16*caps[i]):0;
            fill(c,x,249,x+8,328,0xff102d26);
            if(lit>0)fill(c,x,329-5*Math.min(11,lit),x+8,328,VF);
            if(lit>11)fill(c,x,329-5*Math.min(14,lit),x+8,273,AMBER);
            if(lit>14)fill(c,x,329-5*lit,x+8,258,0xffff5343);
            if(cap>lit)fill(c,x,329-5*cap,x+8,333-5*cap,cap>14?0xffff6657:0xffffcf77);
        }
        for(int i=1;i<16;i++)fill(c,439,328-i*5,759,329-i*5,0xff05110f);
        if(live){
            for(int i=0;i<scale.length;i++)
                mono(c,scale[i],444+50*i,345,12,0xff91c5b4,i==0?Paint.Align.LEFT:Paint.Align.CENTER);
        }
    }
    /** 폰: no music signal comes there, so the counter's screen shows the engine as the needles do: its rpm, a bar a second over the last
     *  32, the last one now. Upright the bars take the height that is left (ey). */
    private final float[] past=new float[AmpSpectrum.BANDS];private Telemetry.Series heard;private long pastAt;
    private void engine(Canvas c){
        int n=past.length,rows=16+(int)(ey/5);float foot=328+ey,rpm=v(0),top=prof.maxRpm;
        if(ey>0)fill(c,400,480,800,480+ey,0xff202123);
        round(c,414,208,784,461+ey,6,0xff06100c);line(c,440,352+ey,758,352+ey,1,0xff285043);
        bold(c,"ENGINE RPM",440,241,13,0xfface5d4,Paint.Align.LEFT);bold(c,fmt("%.0f",RpmText.step(rpm)),758,241,15,VF,Paint.Align.RIGHT);
        mono(c,"-32 s",440,345+ey,12,0xff91c5b4,Paint.Align.LEFT);mono(c,"-16 s",600,345+ey,12,0xff91c5b4,Paint.Align.CENTER);mono(c,"0",758,345+ey,12,0xff91c5b4,Paint.Align.RIGHT);
        if(model!=null&&(now-pastAt>=250||now<pastAt)){pastAt=now;java.util.Arrays.fill(past,0);
            if(heard==null)heard=new Telemetry.Series((int)(n*1000/Telemetry.HISTORY_STEP_MS)+2);
            for(int i=0,k=model.history(0,now,n*1000,heard);i<k;i++){int at=n-1-(int)(now/1000-heard.times[i]/1000);if(at>=0&&heard.valid[i])past[at]=heard.values[i];}}
        if(!Float.isNaN(rpm))past[n-1]=rpm;
        int amber=(int)(rows*(prof.redline-1000)/top),red=(int)(rows*prof.redline/top);
        for(int i=0;i<n;i++){float x=440+10*i;int lit=Math.min(rows,Math.round(rows*past[i]/top));
            fill(c,x,foot-5*rows+1,x+8,foot,0xff102d26);
            if(lit>0)fill(c,x,foot+1-5*Math.min(amber,lit),x+8,foot,VF);
            if(lit>amber)fill(c,x,foot+1-5*Math.min(red,lit),x+8,foot-5*amber,AMBER);
            if(lit>red)fill(c,x,foot+1-5*lit,x+8,foot-5*red,0xffff5343);}
        for(int i=1;i<rows;i++)fill(c,439,foot-i*5,759,foot+1-i*5,0xff05110f);
    }
    /** The faces of a meter: RMS and peak dB (DeckMotion.Scale), pedal %, boost bar (from -0.2, as every boost scale here). */
    static final int RMS=0,PEDAL=1,BOOST=2,PEAK=3;
    private static boolean music(int kind){return kind==RMS||kind==PEAK;}
    private Bitmap dial(int kind){
        Bitmap face=opaqueBitmap(180,127);
        Canvas c=new Canvas(face);
        blit(c,meter,0,0,244,118,0,0,180,127);
        scaleMarks(c,kind);
        return face;
    }
    private void scaleMarks(Canvas c,int kind){
        r.set(CX-RAD,CY-RAD,CX+RAD,CY+RAD);
        p.setStyle(Paint.Style.STROKE);
        int[] marks=(kind==PEAK?DeckMotion.Scale.PEAK:DeckMotion.Scale.RMS).marks;   // the music's seven numbers, evenly spaced
        float red=music(kind)?5f/6:DeckMotion.RED_FRACTION;
        p.setStrokeWidth(1.5f);p.setColor(BLACK);c.drawArc(r,-90+angle(0),SWEEP*red,false,p);
        p.setStrokeWidth(4);p.setColor(RED);c.drawArc(r,-90+angle(red),SWEEP*(1-red),false,p);
        int count=music(kind)?36:kind==PEDAL?20:Math.round((boostLimit-BoostCluster.LO)*10);
        for(int i=0;i<=count;i++){
            float at=i/(float)count,d=angle(at);
            int color=at>=red-.001f?RED:BLACK,bar10=i-2;   // boost: a tick each 0.1 bar from -0.2, a number each 0.5
            boolean numbered=music(kind)?i%6==0:kind==PEDAL?i%4==0:bar10%5==0;
            float end=RAD+(numbered?8:music(kind)&&i%3==0?5:3);
            line(c,px(CX,RAD,d),py(CY,RAD,d),px(CX,end,d),py(CY,end,d),numbered?1.7f:1,color);
            if(!numbered)continue;
            if(music(kind))bold(c,String.valueOf(marks[i/6]),px(CX,78,d)+(i==0?5:i<12?-4:i<18?-2:0),py(CY,78,d)+(i==0?0:4),11,color,Paint.Align.CENTER);
            else bold(c,kind==PEDAL?String.valueOf(i*5):Fmt.f("%.1f",bar10/10f),px(CX,77,d),py(CY,77,d)+(i==0||i==count?0:4),11,color,Paint.Align.CENTER);
        }
    }
    private void vu(Canvas c,float x,Bitmap face,int kind,float n,String unit,String mode,String reading,boolean hot){
        c.save();c.translate(x,71);
        if(face!=null)blit(c,face,0,0,180,127,0,0,180,127);
        else{round(c,6,8,174,118,5,FACE);scaleMarks(c,kind);}
        bold(c,unit,CX,82,music(kind)?17:15,BLACK,Paint.Align.CENTER);
        fitText(c,mode,13,104,12,66,BLACK,Paint.Align.LEFT,Typeface.DEFAULT_BOLD);
        bold(c,reading,167,104,12,BLACK,Paint.Align.RIGHT);
        c.clipRect(10,14,170,111);
        float d=angle(n),tx=px(CX,RAD+6,d),ty=py(CY,RAD+6,d);
        line(c,CX+3,CY,tx+3,ty+2,2.5f,0x55321e12);
        line(c,CX,CY,tx,ty,1.8f,0xff211810);
        line(c,px(CX,RAD-11,d),py(CY,RAD-11,d),tx,ty,1.8f,0xffd9381d);
        dot(c,CX,CY,10,BLACK);
        ring(c,CX,CY,8,1,0xffb69166);
        if(hot)dot(c,158,30,10,0x4aff3c09);
        dot(c,158,30,5,BLACK);
        dot(c,158,30,3.8f,hot?0xffff4322:0xff762917);
        if(hot)dot(c,157,28,1.2f,0xffffd67e);
        c.restore();
    }
    static String mmss(long ms){long s=ms/1000;return Fmt.f("%02d:%02d",s/60,s%60);}
}
