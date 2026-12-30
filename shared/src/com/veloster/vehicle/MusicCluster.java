package com.veloster.vehicle;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * 음악 screen (ClusterPicker.MUSIC): the track is the main thing, the drive a strip. Left: the album art in a square cell of
 * its own, edge to edge (the race page's empty cover, the same size, when there is none), under it the position bar between
 * the times and the stock media keys (◀◀ ▶/❚❚ ▶▶, VehicleDash.requestMedia through CassetteCluster.keyCmd). Right, the wide
 * part: with lyrics the title and artist in two short lines, then the synced lyrics the phone sent (LyricLayout: the line now
 * large and centred, as many before and after as fit, a long line on two lines); without, the source, play state and the
 * title, artist and album large. Bottom right, one cell (owner 12-12 3rd): speed and gear large, then the RPM bar
 * and boost · oil · coolant · intake, in the track's colours (values white as the lyrics, labels and the bar the music
 * colour). Long titles
 * end in … (one rule everywhere on this screen).
 * Owner 12-12: the art blurred large behind it all with two soft blobs of the music colour, the cells see-through; a new
 * track crossfades and slides its title in. Owner 12-12 (2nd, "너무 끊기네"): no 노래방 fill, the blobs stay put, and
 * everything that does not move (backdrop, blobs, the cover, every cell) is one opaque picture made once a track (Look): a
 * frame copies it and draws the text over. 3rd: 차 연동 효과 (the art's edge glowing with RPM, red at the shift point) out,
 * it stuttered in the car.
 * B (Look, owner 12-19): the same places, in B's shapes: round faces without frames (the art's too), thin numbers, regular
 * names, pill keys (play / pause the accent one) and pill choices in the settings window; the warm greys under the music colour.
 */
final class MusicCluster extends ClusterKit {
    static final int BG=PitRenderer.BG,PANEL=PitRenderer.PANEL,LINE=PitRenderer.LINE,BLUE=PitRenderer.BLUE,WHITE=PitRenderer.WHITE,MUTED=PitRenderer.MUTED,
        DIM=0xff5f7079;
    /** The cells' fill under the music colour: B's warm grey face (Look.S2, owner 12-19), the art's tint over it (AlbumColor). */
    static int fill(){return Look.S2;}
    /** The art (CV square at AL, TOP), the keys' cell under it (to BOT) with the bar and the three keys; the right panel (BL..BR,
     *  to INFO_B); the drive strip. Owner 12-09: the art narrower, its cell no wider than the picture, the room to the lyrics. */
    static final float AL=18,TOP=60,CV=272,AR=AL+CV,CTL_T=TOP+CV+8,BOT=468,BAR_Y=374,KEY_T=402,KEY_B=456,BL=AR+8,INFO_B=356,STRIP_T=364;
    /** The right panel's edge, and what stands from it: 782 in the car, further on a phone lying down (wide). */
    static float BR,RR,SUB_W,ST_X,GX;private static float wide=-1;
    static{wide(0);}
    /** The page x px wider than the car's (ClusterKit.ex): the panel with the lyrics and the drive strip take it. */
    private static void wide(float x){if(x==wide)return;wide=x;BR=782+x;RR=BR-16;SUB_W=(RR-RL)/4;ST_X=BR-16-GEAR_W;GX=BR-22;}
    /** The body's width, and the factor its panel's words grow by with it. */
    private static float pageW(){return own()?800:800+wide;}
    private static float more(){return 1+wide/900;}
    static final float[] KEY_L={34,117,200},KEY_R={108,191,274};
    MusicCluster(){themed=true;lay.before=1;}
    /** 가사 글씨 (owner 12-10, pit_vehicle_ui "lyric_size", synced to the phone): a step of SCALE, 1 = 보통. */
    static volatile int lyricSize=1;
    /** The steps' factors on 24 / 15 px (owner 12-12: larger than the floating window's LyricLayout.SCALE; 보통 = the old 크게).
     *  A step saved before (on .8 / 1 / 1.25 / 1.5) moves to the step of the same size, 작게 to the new 작게 (fromOld). */
    static final float[] SCALE={1f,1.25f,1.5f,1.8f};
    static float scale(int step){return SCALE[LyricLayout.clean(step)];}
    static int fromOld(int old){old=LyricLayout.clean(old);return old<=1?0:old-1;}
    /** 음악 화면 색 (owner 12-10): the accent and panel fill from the art, faded on a new track (AlbumColor); 테마: as before.
     *  Not the lyrics: they stay white (owner 12-10). */
    final AlbumColor album=new AlbumColor();
    private int acc,fillNow;
    /** acc and fillNow are final colours (the theme's already in them): drawn as they are, not through the theme again. */
    @Override protected int col(int c){int rgb=c&0xffffff;c=rgb==(acc&0xffffff)||rgb==(fillNow&0xffffff)?c:Look.map(c);return ta<1?c&0xffffff|Math.round((c>>>24)*ta)<<24:c;}   // B: N palette colours as Look's greys and the theme's accent   // ponytail: an N palette colour equal to one of them would skip its mapping

    @Override boolean showsMusic(){return true;}
    @Override boolean ownsMediaToggle(){return true;}
    /** ◀◀ previous, ▶/❚❚ play or pause (the race panel's toggle), ▶▶ next; the gear opens the screen's own settings (a tap
     *  outside them closes them). */
    @Override boolean tap(float x,float y){
        wide(own()?0:ex);if(panel)return panelTap(x,y);
        if(on(x,y,gx())){panel=true;return true;}
        if(on(x,y,ex())){full=!full;fullEdited=true;return true;}   // 가사 전체 화면 ↔ the page
        MediaState.Snapshot m=music;
        if(full&&!port())return m!=null&&m.lyrics!=null&&m.lyrics.tap(x,y,m.nowMs(),0,lyTop(),800,52+bodyH);   // no keys here
        if(m!=null&&m.lyrics!=null&&(port()?m.lyrics.tap(x,y,m.nowMs(),0,full?lyTop():CT+CS,800,lyB):m.lyrics.tap(x,y,m.nowMs())))return true;   // plain lyrics: a line back / on (Lrc.tap)
        if(!full&&padN>0)return padTap(x,y);
        if(full||y<keyT()-6||y>keyB()+6)return false;
        for(int i=0;i<keyN;i++){float[] e=kx(i);float g=half();if(x>=e[0]-g&&x<=e[1]+g){int k=cmd(i);CassetteCluster.keyCmd=k==0?TOGGLE:k;pressed=i;pressedAt=now;return true;}}
        return false;
    }
    // ---- 라디오 즐겨 듣는 방송 (owner 12-27): the stock radio's saved stations where a song has its bar and keys, only while the
    // radio is on and it has some (Snapshot.presets). Two rows of three; past six the last key turns the page.
    static final float PAD_T=CTL_T+6,PAD_H=55,PAD_G=6,PAD_L=AL+6,PAD_W=(CV-12-2*PAD_G)/3;
    private int padPage,padN,padPages=1;private int[] padOf;
    /** The keys shown now (0: none); the page stays inside the list. */
    private void pads(MediaState.Snapshot m){
        int[] s=m==null||own()?null:m.presets;if(s!=padOf){padOf=s;padPage=0;}
        int n=s==null?0:s.length;padPages=n<=6?1:(n+4)/5;padN=n<=6?n:Math.min(5,n-padPage*5)+1;
    }
    /** Key i's station in kHz, 0 the page key. */
    private int station(int i){return padPages>1&&i==padN-1?0:padOf[padPage*5+i];}
    private int padAt(float x,float y){
        for(int i=0;i<padN;i++){float l=padL(i),t=padT(i);if(x>=l-3&&x<=l+PAD_W+3&&y>=t-3&&y<=t+PAD_H+3)return i;}return -1;}
    private static float padL(int i){return PAD_L+i%3*(PAD_W+PAD_G);}
    private static float padT(int i){return PAD_T+i/3*(PAD_H+PAD_G);}
    private boolean padTap(float x,float y){
        int i=padAt(x,y);if(i<0)return false;
        int k=station(i);if(k==0)padPage=(padPage+1)%padPages;else CassetteCluster.keyCmd=k;
        pressed=i;pressedAt=now;return true;
    }
    private void padDraw(Canvas c,MediaState.Snapshot m){
        for(int i=0;i<padN;i++){int k=station(i);float l=padL(i),t=padT(i);boolean on=k!=0&&k==m.khz,down=i==pressed&&now-pressedAt<250&&now>=pressedAt;
            if(on||down)face(c,l,t,l+PAD_W,t+PAD_H,Look.R_BTN,on?acc|0xff000000:Look.mix(Look.S3,acc,.3f));   // the rest are in the still
            if(k==0){if(padTextOf!=padPage*100+padPages){padTextOf=padPage*100+padPages;padText=(padPage+1)+"/"+padPages+" ▶";}text(c,padText,l+PAD_W/2,t+PAD_H/2+5,14,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);}
            else bold(c,padName(i,k),l+PAD_W/2,t+PAD_H/2+7,20,on?ink(acc):WHITE,Paint.Align.CENTER);}
    }
    private String padText;private int padTextOf=-1;private final int[] padKhz=new int[6];private final String[] padNames=new String[6];
    private String padName(int i,int khz){if(padKhz[i]!=khz){padKhz[i]=khz;padNames[i]=MediaState.mhz(khz);}return padNames[i];}
    @Override void taps(Taps t){
        wide(own()?0:ex);if(panel){add(t,"music.close","close","",CL_L,CL_T,PX1-10,CL_B,Taps.TAP);
            if(syncs(music)&&LyricSync.allOn){add(t,"music.all.slower","all songs' lyrics later","",SL_L,SA_T,SL_R,SA_B,Taps.TAP|Taps.HOLD);add(t,"music.all.faster","all songs' lyrics earlier","",FA_L,SA_T,FA_R,SA_B,Taps.TAP|Taps.HOLD);add(t,"music.all.sync0","all songs' lyrics timing reset","",RS_L,SA_T,RS_R,SA_B,Taps.TAP);}
            if(syncs(music)){add(t,"music.slower","lyrics later","",SL_L,SB_T,SL_R,SB_B,Taps.TAP|Taps.HOLD);add(t,"music.faster","lyrics earlier","",FA_L,SB_T,FA_R,SB_B,Taps.TAP|Taps.HOLD);add(t,"music.sync0","lyrics timing reset","",RS_L,SB_T,RS_R,SB_B,Taps.TAP);}
            for(int i=0;i<SCALE.length;i++)add(t,"music.size"+i,"lyrics size "+(i+1),i==lyricSize?"selected":"",SL_L+i*SZ_W,SZ_T-4,Math.min(RS_R,SL_L+(i+1)*SZ_W),SZ_B+4,Taps.TAP);
            add(t,"music.color0","album art colour",AlbumColor.on?"selected":"",SL_L,CO_T-4,SL_L+CO_W,CO_B+4,Taps.TAP);add(t,"music.color1","theme colour",AlbumColor.on?"":"selected",SL_L+CO_W,CO_T-4,RS_R,CO_B+4,Taps.TAP);
            return;}
        float hw=hw(),hh=hh(),hy=gy();t.add("music.settings","music screen settings","",gx()-hw,hy-hh,gx()+hw,hy+hh,Taps.TAP);
        t.add("music.full","lyrics full screen",full?"on":"off",ex()-hw,hy-hh,ex()+hw,hy+hh,Taps.TAP);
        if(full)return;
        for(int i=0;i<padN;i++){int k=station(i);float l=padL(i),y=padT(i);t.add(k==0?"music.page":"music.station"+k,k==0?"more stations":"radio station (sound: no test)",k!=0&&music!=null&&k==music.khz?"selected":"",l-3,y-3,l+PAD_W+3,y+PAD_H+3,Taps.TAP);}
        String[] k={"previous (sound: no test)","play / pause (sound: no test)","next (sound: no test)"};
        for(int i=0;i<keyN;i++){int c=cmd(i);float[] e=kx(i);float g=half();boolean r=c==RANDOM,q=c==REPEAT;
            t.add(r?"music.random":q?"music.repeat":"music.key"+(c+1),r?"shuffle (sound: no test)":q?"repeat one (sound: no test)":k[c+1],r||q?lit(c,music)?"on":"off":"",e[0]-g,keyT()-6,e[1]+g,keyB()+6,Taps.TAP);}}
    /** The keys the track's source takes (MediaState.keys), as last drawn: the still, the frame and a tap agree. */
    private int keyN=3;
    /** Beside them 랜덤 at the left and 반복 at the right where the source has them (USB, 내 음악: MediaState.modeKeys); not on an
     *  upright phone, where five would be under a finger wide. */
    static final int RANDOM=7,REPEAT=8;
    private int cmd(int i){return keyN==5?i==0?RANDOM:i==4?REPEAT:i-2:MediaState.keyCmd(keyN,i);}
    /** What a finger may miss a key by: half the gap to the next one. */
    private float half(){return keyN==5?3:5;}
    private static boolean lit(int cmd,MediaState.Snapshot m){return m!=null&&(cmd==RANDOM?MediaState.shuffled(m.playMode):MediaState.repeatsOne(m.playMode));}
    private void key(Canvas c,int cmd,MediaState.Snapshot m,boolean playing,float x,float y,float k){
        if(cmd<RANDOM){bold(c,cmd<0?"◀◀":cmd>0?"▶▶":playing?"❚❚":"▶",x,y+8*k,22*k,cmd==0?ink(acc):WHITE,Paint.Align.CENTER);return;}
        int ink=lit(cmd,m)?acc:MUTED;float w=2.2f*k;   // on: the music colour, and a dot under it
        if(cmd==RANDOM){for(int s=-1;s<=1;s+=2){float a=y-6*s*k,b=y+6*s*k;   // two lines crossing, each to its arrow
                line(c,x-10*k,a,x-5*k,a,w,ink);line(c,x-5*k,a,x+4*k,b,w,ink);line(c,x+4*k,b,x+10*k,b,w,ink);line(c,x+10*k,b,x+7*k,b-3*k,w,ink);line(c,x+10*k,b,x+7*k,b+3*k,w,ink);}}
        else{line(c,x-9*k,y+2*k,x-9*k,y-6*k,w,ink);line(c,x-9*k,y-6*k,x+9*k,y-6*k,w,ink);line(c,x+9*k,y-6*k,x+6*k,y-9*k,w,ink);line(c,x+9*k,y-6*k,x+6*k,y-3*k,w,ink);   // round and round, 1 in it
            line(c,x+9*k,y-1*k,x+9*k,y+7*k,w,ink);line(c,x+9*k,y+7*k,x-9*k,y+7*k,w,ink);line(c,x-9*k,y+7*k,x-6*k,y+4*k,w,ink);line(c,x-9*k,y+7*k,x-6*k,y+10*k,w,ink);
            text(c,"1",x,y+4.5f*k,10*k,ink,Paint.Align.CENTER,Typeface.DEFAULT_BOLD);}
        if(ink==acc)face(c,x-2*k,y+15*k,x+2*k,y+19*k,2*k,acc);
    }
    private float[] kx(int i){if(port()){float l=PM+2*HALF+PG,w=(800-2*l-(keyN-1)*PG)/keyN;pk[0]=l+i*(w+PG);pk[1]=pk[0]+w;return pk;}
        if(keyN==5){pk[0]=AL+6+i*53.2f;pk[1]=pk[0]+47.2f;return pk;}   // five: the cell edge to edge, 6 between
        return MediaState.keyX(KEY_L,KEY_R,keyN,i);}
    private final float[] pk=new float[2];
    private static float keyT(){return port()?rowT():KEY_T;}
    private static float keyB(){return port()?rowT()+kh:KEY_B;}
    /** keyCmd for the play / pause toggle (VehicleDash maps it to requestMedia(0)). */
    static final int TOGGLE=6;
    private int pressed=-1;private long pressedAt;

    @Override protected void draw(Canvas c){
        wide(own()?0:ex);MediaState.Snapshot m=music;boolean on=m!=null&&m.title.length()>0;
        acc=album.color(on?artwork:null,col(BLUE),fill(),now);fillNow=album.bg;   // 음악 화면 색: two ints a frame, the art measured once
        keyN=MediaState.keys(m);if(keyN==3&&MediaState.modeKeys(m)&&!port())keyN=5;pads(m);look(on?artwork:null);track(m,on);if(port())arrange(m,on);else lyAt=-1;
        float f=lookAt<0?1:AlbumColor.ease((now-lookAt)/(float)FADE_MS);if(f>=1)old=null;
        if(f<1)blit(c,backS[old.slot],0,52,1);   // the last track's under the new one while it fades in
        if(backS[cur.slot]!=null)blit(c,backS[cur.slot],0,52,f);else still(c,null,0);   // no room for the picture: drawn as it is
        if(port()){page(c,m,on,f);return;}
        if(full){full(c,m,on,f);return;}
        boolean playing=on&&m.playState==1;
        if(padN>0)padDraw(c,m);else keys(c,m,on,playing);
        if(!on)nothing(c);
        else if(m.lyrics!=null)lyrics(c,m,playing);
        else{text(c,source(m),BL+16,TOP+24,12,acc,Paint.Align.LEFT,Typeface.DEFAULT);
            if(m.playState>=0)text(c,t(playing?"재생 중":"일시정지"),ST_X,TOP+24,12,playing?acc:MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
            if(!panel)big(c,m);}
        strip(c);
        if(panel)panel(c,on?m:null);
    }
    /** The position bar between its times and the transport keys. */
    private void keys(Canvas c,MediaState.Snapshot m,boolean on,boolean playing){
        long pos=on?m.nowMs():-1,dur=on?m.durationMs:-1;
        String ts=MediaState.time(pos),te=MediaState.time(dur);   // the times either side of the bar
        Typeface thin=TachoCluster.light();float bl=KEY_L[0]+width(ts,13,thin)+8,br=KEY_R[2]-width(te,13,thin)-8;
        text(c,ts,KEY_L[0],BAR_Y+5,13,WHITE,Paint.Align.LEFT,thin);
        text(c,te,KEY_R[2],BAR_Y+5,13,MUTED,Paint.Align.RIGHT,thin);
        face(c,bl,BAR_Y-2,br,BAR_Y+2,2,Look.S3);   // B: a 4 px round line
        if(pos>=0&&dur>0)face(c,bl,BAR_Y-2,Math.max(bl+4,bl+(br-bl)*Math.min(1f,pos/(float)dur)),BAR_Y+2,2,acc);
        for(int i=0;i<keyN;i++){boolean down=i==pressed&&now-pressedAt<250&&now>=pressedAt;int cmd=cmd(i);float[] e=kx(i);
            if(down)face(c,e[0],KEY_T,e[1],KEY_B,Look.R_BTN,cmd==0?Look.mix(acc,Look.BG,.3f):Look.mix(Look.S3,acc,.3f));   // the rest are in the still
            key(c,cmd,m,playing,(e[0]+e[1])/2,(KEY_T+KEY_B)/2,1);}
    }
    /** The cells' fill alpha over the backdrop (owner 12-12: the blurred art shows through, the text stays readable). */
    static final int SEE=0x80;
    /** A B face (Look): round, no frame, in argb as it is (not through col). */
    private void face(Canvas c,float l,float t,float rr,float b,float rad,int argb){p.setStyle(Paint.Style.FILL);p.setColor(argb);cellRect.set(l,t,rr,b);c.drawRoundRect(cellRect,rad,rad,p);}
    /** Text on a fill of colour a: black, or white on a dark one (Look.onAccent for the music colour). */
    private static int ink(int a){return Theme.contrast(0xff000000,a)>=Theme.contrast(0xffffffff,a)?0xff000000:0xffffffff;}
    private final android.graphics.Path clip=new android.graphics.Path();
    /** A track's still, made once when its art, colour or theme changes, into one of two kept bitmaps (the other holds the
     *  last track's while it fades out; ENGINE_UI_RULES 3-3, 3-4: made only on first sight, reused): the body (800 x BODY_H,
     *  opaque) with the art blurred over it, darkened (no art: the page's background), two soft blobs in the music colour, the
     *  art in its square (or the empty cover) and every cell, see-through. A frame copies it 1:1 (owner 12-12: it drew the
     *  backdrop, two moving blobs, the cover and seven see-through cells each frame, 13 ms against 9 before them on a 4.2
     *  emulator, and the blobs and the fill moved in jumps at the page's 5 frames a second). */
    static final class Still{Bitmap art;int slot;int key;int shape;boolean albumOn;}
    private Still cur,old;
    private final Bitmap[] backS=new Bitmap[2];
    /** Looks made (MusicLookTest: one a picture, none a frame). */
    static int looks;
    /** Whether a crossfade is running (MusicLookTest). */
    boolean fading(){return old!=null;}
    /** Whether a frame now differs from the next without new values: a crossfade, a title sliding in (VehicleDash and the
     *  phone draw faster only then; the page is otherwise still between values). */
    boolean moving(){return old!=null||slide()>0||port()&&lyAt>0&&now-lyAt<LY_MS;}
    /** When cur came (the crossfade from old, FADE_MS); -1: shown at once (the first sight, back on screen). */
    private long lookAt=-1;
    static final long FADE_MS=700;
    private final Paint soft=new Paint(Paint.FILTER_BITMAP_FLAG),flat=new Paint(0);
    private final android.graphics.Rect src=new android.graphics.Rect();
    private final RectF dst=new RectF();
    private void look(Bitmap a){
        if(a!=null&&a.isRecycled())a=null;
        int bg=album.bgTo(),key=(((col(BLUE)*31+col(LINE))*31+col(PANEL))*31+bg+Look.key())*31+com.veloster.i18n.UiText.language().hashCode();key=key*31+keyN+16*padN;key=key*31+shape();if(full&&!phone)key=key*31+(line(music)?1:0);   // what the still is drawn in (B day / night; its labels: the language)
        if(cur!=null&&cur.key==key&&cur.albumOn==AlbumColor.on&&(cur.art==a||same(cur.art,a))){cur.art=a;return;}   // the same picture sent again (a URI source re-reads its file): kept
        boolean turned=cur!=null&&cur.shape!=shape();   // 전체 화면 opened or closed, the phone turned: at once, no fade
        Still l=new Still();looks++;l.shape=shape();l.art=a;l.key=key;l.albumOn=AlbumColor.on;l.slot=cur==null?0:1-cur.slot;
        int shown=fillNow,shownAcc=acc,to=AlbumColor.target(a,col(BLUE));fillNow=bg;acc=to;   // the cells and labels in the colours the fade ends on (col() leaves fillNow and acc as they are)
        try{float q=q();Bitmap b=backS[l.slot]=slot(backS[l.slot],Math.round(pageW()*q),Math.round(bodyH()*q));Canvas bc=new Canvas(b);bc.scale(q,q);bc.translate(0,-52);still(bc,a,to);b.setHasAlpha(false);}   // opaque: a frame copies it without blending
        catch(OutOfMemoryError e){backS[l.slot]=null;}
        finally{fillNow=shown;acc=shownAcc;}
        if(cur!=null&&seen&&!turned&&backS[cur.slot]!=null&&backS[l.slot]!=null){old=cur;lookAt=now;}else{old=null;lookAt=-1;}   // ponytail: mid-fade the older one just goes (its slot is the new one's)
        cur=l;seen=true;
    }
    /** What does not move, in screen coordinates (look() draws it into the still; a frame only when the still could not be
     *  made: then without the blurred art). */
    private void still(Canvas c,Bitmap a,int blobColor){
        boolean art=a!=null&&a.getWidth()>0&&a.getHeight()>0;soft.setAlpha(255);
        Bitmap s=art?blurred(a):null;
        float foot=52+bodyH(),by=bodyH()/(float)BODY_H,y1=52+168*by,y2=52+278*by;
        if(s!=null){dst.set(0,52,pageW(),foot);c.drawBitmap(s,null,dst,soft);s.recycle();}else fill(c,0,52,pageW(),foot,BG);
        if(blobColor!=0){Bitmap bl=blob(blobColor);float r=BLOB_D/2f;   // two soft blobs, where they used to drift around
            soft.setAlpha(BLOB_A);dst.set(250-r,y1-r,250+r,y1+r);c.drawBitmap(bl,null,dst,soft);
            soft.setAlpha(BLOB_A*4/5);dst.set(590-r,y2-r,590+r,y2+r);c.drawBitmap(bl,null,dst,soft);soft.setAlpha(255);bl.recycle();}
        if(own()){raw(c,0,52,800,foot,fillNow&0xffffff|SEE<<24);raw(c,0,52,800,foot,DARKER);if(!phone)marks(c,a);return;}   // a layer darker: the lines stand on the art itself
        if(art){int w=a.getWidth(),h=a.getHeight(),sq=Math.min(w,h);src.set((w-sq)/2,(h-sq)/2,(w+sq)/2,(h+sq)/2);dst.set(AL,TOP,AR,TOP+CV);
            c.save();clip.reset();clip.addRoundRect(dst,Look.R_CARD,Look.R_CARD,android.graphics.Path.Direction.CW);c.clipPath(clip);   // B: round corners (into the still's bitmap only: a software canvas)
            c.drawBitmap(a,src,dst,soft);c.restore();}
        else{face(c,AL,TOP,AR,TOP+CV,Look.R_CARD,Look.S3);
            bold(c,"♪",AL+CV/2,TOP+CV*.61f,CV*.35f,BLUE,Paint.Align.CENTER);
            text(c,"ALBUM ART",AL+CV/2,TOP+CV*.84f,13,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);}
        int see=fillNow&0xffffff|SEE<<24;   // B: faces, no frames
        face(c,AL,CTL_T,AR,BOT,Look.R_CARD,see);
        for(int i=0;i<keyN;i++){float[] e=kx(i);face(c,e[0],KEY_T,e[1],KEY_B,Look.R_BTN,cmd(i)==0?acc|0xff000000:Look.S3&0xffffff|0xc0<<24);}   // pill keys, play / pause the accent one
        for(int i=0;i<padN;i++)face(c,padL(i),padT(i),padL(i)+PAD_W,padT(i)+PAD_H,Look.R_BTN,Look.S3&0xffffff|0xc0<<24);
        face(c,BL,TOP,BR,INFO_B,Look.R_CARD,see);gear(c,GX,GY,1);corners(c,GX-APART,GY,1,true);
        face(c,BL,STRIP_T,BR,BOT,Look.R_CARD,see);stripStill(c);
    }
    /** Whether a and b look the same: their size and a 5 x 5 grid of pixels (no copy: getPixel). */
    static boolean same(Bitmap a,Bitmap b){
        if(a==null||b==null||a.isRecycled()||b.isRecycled()||a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight())return false;
        int w=a.getWidth(),h=a.getHeight();
        for(int y=0;y<5;y++)for(int x=0;x<5;x++){int px=(2*x+1)*w/10,py=(2*y+1)*h/10;if(a.getPixel(px,py)!=b.getPixel(px,py))return false;}
        return true;
    }
    /** b cleared for a new picture, or made w x h when there is none (only then). */
    private static Bitmap slot(Bitmap b,int w,int h){
        if(b!=null&&!b.isRecycled()&&b.getWidth()==w&&b.getHeight()==h){b.eraseColor(0);return b;}   // eraseColor also marks it changed (4.2 re-uploads the texture)
        return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    }
    private boolean seen;
    /** The body under the header, the still's size. */
    static final int BODY_H=428;
    // ---- 가사 전체 화면 (owner 12-24, 나: 곡 한 줄): one line of the track (small art, title, artist · album) over its progress,
    // the rest the lyrics: one sung line, the line now, the lines to come. ⛶ left of the gear opens it, the same place closes
    // it. This device's own (pit_vehicle_ui / sd "music_full", not in CarOutlet.SYNC); the header stays (car), the phone's
    // 상단바 숨기기 is as set. A band under the header (길안내, 알림) covers the track's line, never the lyrics (from y 118).
    static volatile boolean full,fullEdited;
    /** The phone's shape: the body's height in units 800 wide, and the track line's scale (upright: held closer, narrower). */
    static int bodyH=BODY_H;static float uk=1;static boolean phone;
    static void shape(int h,boolean up){bodyH=Math.max(200,h);uk=up?1.6f:1;phone=true;}
    static final int DARKER=0x59000000;
    private static boolean port(){return phone&&uk>1;}
    /** Drawn in the body's own shape: 전체 화면, and the phone's page upright. */
    private static boolean own(){return full||port();}
    private static int bodyH(){return own()?bodyH:BODY_H;}
    /** The body's foot, and the line PageCeremony's light runs along there (0: the car's page). */
    static float foot(){return 52+bodyH();}
    static float rail(){return port()?foot()-FOOT-KH-34:full?52+56*uk:0;}
    private static float u(){return full?uk:1;}
    /** What a still of another shape cannot fade into. */
    private static int shape(){return own()?bodyH:Math.round(wide);}
    /** The still's px a unit: on the phone's 전체 화면 it holds only the blur (the marks are drawn sharp each frame); a preview in the car's list as the other faces (ClusterKit.q). */
    private static float q(){return phone?own()?.25f:1:Example.on()?PREVIEW:1;}
    @Override void body(Canvas c){c.clipRect(0,52,own()?800:800+ex,52+bodyH());}
    /** The gear's and ⛶'s middle, 52 apart (a finger's width each: on()), in either view. */
    static final float APART=52;
    private static float gx(){return port()?800-PM-HALF:800-(800-GX)*u();}
    private static float ex(){return port()?PM+HALF:gx()-APART*u();}
    private static float gy(){return port()?rowT()+kh/2:52+(GY-52)*u();}
    private static float hw(){return port()?HALF+PG/2:APART/2*u();}
    private static float hh(){return port()?(kh+PG)/2:APART/2*u();}
    private static boolean on(float x,float y,float cx){return Math.abs(x-cx)<=hw()&&Math.abs(y-gy())<=hh();}
    /** On ⛶ or the gear where they are at the top (the phone's hidden bar is pulled down there). */
    static boolean key(float x,float y){return !port()&&(on(x,y,gx())||on(x,y,ex()));}
    /** The first lyric line's top: under the track line and its progress. */
    private static float lyTop(){return 52+(port()?58:66)*uk;}   // upright its progress is down between the buttons
    /** The track line shows: lyrics below it (without them the title is the page). */
    private static boolean line(MediaState.Snapshot m){return m!=null&&m.title.length()>0&&m.lyrics!=null;}
    private void raw(Canvas c,float l,float t,float r,float b,int argb){p.setStyle(Paint.Style.FILL);p.setColor(argb);c.drawRect(l,t,r,b,p);}
    /** ⛶: four corners, out = open, in = back. */
    private void corners(Canvas c,float x,float y,float k,boolean out){
        float a=(out?9:3.5f)*k,b=(out?3.5f:10)*k,e=out?1.2f*k:0;   // the bend, the ends, the bend's square end
        for(int sx=-1;sx<=1;sx+=2)for(int sy=-1;sy<=1;sy+=2){line(c,x+sx*(a+e),y+sy*a,x+sx*b,y+sy*a,2.4f*k,acc);line(c,x+sx*a,y+sy*(a+e),x+sx*a,y+sy*b,2.4f*k,acc);}}
    /** What stands still on the line: the art (or ♪), ⛶ and the gear. In the still on the car, each frame on the phone. */
    private void marks(Canvas c,Bitmap a){
        if(line(music))cover(c,a,24,58,44*uk,8*uk);
        corners(c,ex(),gy(),uk,false);gear(c,gx(),gy(),uk);
    }
    private void cover(Canvas c,Bitmap a,float x,float y,float z,float rad){
        dst.set(x,y,x+z,y+z);
        if(a!=null&&!a.isRecycled()&&a.getWidth()>0){int w=a.getWidth(),h=a.getHeight(),sq=Math.min(w,h);src.set((w-sq)/2,(h-sq)/2,(w+sq)/2,(h+sq)/2);
            c.save();clip.reset();clip.addRoundRect(dst,rad,rad,android.graphics.Path.Direction.CW);c.clipPath(clip);c.drawBitmap(a,src,dst,soft);c.restore();}
        else{face(c,x,y,x+z,y+z,rad,Look.S3);bold(c,"♪",x+z/2,y+z*.68f,z*.5f,acc,Paint.Align.CENTER);}
    }
    private void full(Canvas c,MediaState.Snapshot m,boolean on,float f){
        if(phone){soft.setAlpha(Math.round(f*255));marks(c,on?artwork:null);soft.setAlpha(255);}
        float foot=52+bodyH,top=lyTop(),bot=foot-(phone?14:8),dx=slide();
        if(panel)bot=panelTop()-6;
        if(line(m)){float l=24+44*uk+14,r=ex()-APART/2*uk-6;
            if(dx>0){c.save();c.clipRect(l-2,53,r+6*uk,52+54*uk);c.translate(dx,0);}   // a new track's slides in
            fitted(c,m.title,l,58+19*uk,20*uk,15*uk,r-l,WHITE,false);fitted(c,sub(m),l,58+39*uk,14*uk,12*uk,r-l,MUTED,false);
            if(dx>0)c.restore();
            if(m.durationMs>0){float y=52+56*uk;face(c,24,y-1.5f,776,y+1.5f,1.5f,Look.S3);face(c,24,y-1.5f,Math.max(28,24+752*Math.min(1f,Math.max(0,m.nowMs())/(float)m.durationMs)),y+1.5f,1.5f,acc);}
        }
        if(bot-top>=60||!line(m)&&!panel){
            if(!on)text(c,t("재생 중인 곡 없음"),400,(top+bot)/2,24*uk,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
            else if(!line(m)){if(!panel)fullTrack(c,m,top,bot,dx);}
            else lines(c,m,top,bot);}
        window(c,m,on);
    }
    /** The lyrics from edge to edge between top and bot: one sung line, the line now, the lines to come. */
    private void lines(Canvas c,MediaState.Snapshot m,float top,float bot){
        Lrc l=m.lyrics;long pos=m.lyricMs();boolean up=uk>1;float s=scale(lyricSize)*(up?1.5f:1);
        if(l.plain&&!panel){text(c,t("시간 없는 가사 · LRCLIB"),24,bot-4*uk,12*uk,DIM,Paint.Align.LEFT,Typeface.DEFAULT);bot-=20*uk;}
        int i=pos<0&&!l.plain?-1:l.shown(Math.max(0,pos));lay.pastOne=true;
        lay.place(l,i,top,bot,752,36*s,(up?24:22)*s,up?20:16,Typeface.DEFAULT_BOLD,Typeface.DEFAULT);
        for(int k=0;k<lay.n;k++){int tr=lay.tier[k];text(c,lay.text[k],24,lay.y[k],lay.size[k],tr==0?WHITE:tr==1?MUTED:DIM,Paint.Align.LEFT,LyricLayout.face(lay.text[k],tr==0?Typeface.DEFAULT_BOLD:Typeface.DEFAULT,tr==0));}
    }
    private void window(Canvas c,MediaState.Snapshot m,boolean on){
        if(panel){float z=panelK();c.save();c.translate(400,panelTop());c.scale(z,z);c.translate(-(PX0+PX1)/2,-PY0);panel(c,on?m:null);c.restore();}
    }
    /** No lyrics: the track large, and why. */
    private void fullTrack(Canvas c,MediaState.Snapshot m,float top,float bot,float dx){
        float sz=44*uk,w=720;String[] tl=wrap(m.title,sz,w);boolean al=m.album.length()>0;
        float h=tl.length*sz*1.2f+34*uk+(al?30*uk:0),y=(top+bot)/2-h/2+sz*.8f;
        if(dx>0){c.save();c.translate(dx,0);}
        for(String q:tl){fitted(c,q,24,y,sz,sz,w,WHITE,false);y+=sz*1.2f;}
        fitted(c,m.artist.length()==0?"—":m.artist,24,y,24*uk,18*uk,w,MUTED,false);if(al)fitted(c,m.album,24,y+30*uk,18*uk,14*uk,w,DIM,false);
        if(dx>0)c.restore();
        String why=m.noLyrics?t("가사 없음 · LRCLIB"):MediaState.offline;if(why!=null)text(c,why,24,bot-4*uk,13*uk,DIM,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** 전체 화면's settings window: the same one at the foot in the middle, larger on an upright phone, smaller where the body
     *  is low (the phone lying down). Its scale and top; a finger's place back in the window's own coordinates. */
    private static float panelK(){return Math.min(uk,(bodyH-16)/(PY1-PY0));}
    private static float panelTop(){return 52+bodyH-8-(PY1-PY0)*panelK();}
    private static float wx(float x){return own()?(x-400)/panelK()+(PX0+PX1)/2:x;}
    private static float wy(float y){return own()?(y-panelTop())/panelK()+PY0:y;}
    /** taps() in the window: its places as they are on the screen. */
    private void add(Taps t,String id,String label,String state,float l,float top,float r,float b,int how){
        if(own()){float k=panelK(),x0=400-k*(PX0+PX1)/2,y0=panelTop()-k*PY0;l=x0+l*k;r=x0+r*k;top=y0+top*k;b=y0+b*k;}t.add(id,label,state,l,top,r,b,how);}
    /** The art's middle in the body's shape, BW x BH, blurred (three box passes, near a Gaussian), darkened to DARK (the
     *  caller draws it smooth over the body and recycles it). */
    static final int BW=96,BH=52,BLUR=4;static final float DARK=.42f;
    Bitmap blurred(Bitmap a){
        int H=Math.round(bodyH()*800/pageW()),BH=H==BODY_H?MusicCluster.BH:Math.max(16,Math.round(BW*H/800f));   // the body's shape (the phone's 전체 화면)
        int w=a.getWidth(),h=a.getHeight(),bw=Math.min(w,Math.round(h*800f/H)),bh=Math.min(h,Math.round(bw*H/800f));
        src.set((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2);
        Bitmap small=Bitmap.createBitmap(BW,BH,Bitmap.Config.ARGB_8888);dst.set(0,0,BW,BH);new Canvas(small).drawBitmap(a,src,dst,soft);
        int[] px=new int[BW*BH];small.getPixels(px,0,BW,0,0,BW,BH);
        blur(px,BW,BH,BLUR);blur(px,BW,BH,BLUR);blur(px,BW,BH,BLUR);
        for(int i=0;i<px.length;i++){int p=px[i];px[i]=0xff000000|Math.round(((p>>16)&255)*DARK)<<16|Math.round(((p>>8)&255)*DARK)<<8|Math.round((p&255)*DARK);}
        small.setPixels(px,0,BW,0,0,BW,BH);return small;
    }
    /** A box blur of radius r over w x h ARGB pixels, rows then columns, the edges held. */
    static void blur(int[] px,int w,int h,int r){
        int[] t=new int[px.length];
        for(int pass=0;pass<2;pass++){int[] src=pass==0?px:t,dst=pass==0?t:px;int len=pass==0?w:h,lines=pass==0?h:w;
            for(int ln=0;ln<lines;ln++){int sr=0,sg=0,sb=0,n=2*r+1;
                for(int k=-r;k<=r;k++){int q=src[at(ln,Math.max(0,Math.min(len-1,k)),w,pass)];sr+=(q>>16)&255;sg+=(q>>8)&255;sb+=q&255;}
                for(int i=0;i<len;i++){dst[at(ln,i,w,pass)]=0xff000000|(sr/n)<<16|(sg/n)<<8|(sb/n);
                    int out=src[at(ln,Math.max(0,i-r),w,pass)],in=src[at(ln,Math.min(len-1,i+r+1),w,pass)];
                    sr+=((in>>16)&255)-((out>>16)&255);sg+=((in>>8)&255)-((out>>8)&255);sb+=(in&255)-(out&255);}}}
    }
    private static int at(int line,int i,int w,int pass){return pass==0?line*w+i:i*w+line;}
    /** A soft round blob in colour c, BLOB px (full in the middle, gone at the edge: smoothstep), drawn smooth at BLOB_D. */
    static final int BLOB=48,BLOB_D=280,BLOB_A=90;
    static Bitmap blob(int c){
        int[] px=new int[BLOB*BLOB];float r=BLOB/2f;
        for(int y=0;y<BLOB;y++)for(int x=0;x<BLOB;x++){float d=(float)Math.hypot(x+.5f-r,y+.5f-r)/r,a=1-AlbumColor.ease(d);px[y*BLOB+x]=Math.round(a*255)<<24|c&0xffffff;}
        Bitmap b=Bitmap.createBitmap(BLOB,BLOB,Bitmap.Config.ARGB_8888);b.setPixels(px,0,BLOB,0,0,BLOB,BLOB);return b;
    }
    /** b at x, y (whole pixels: a straight copy, no filtering) at alpha. */
    private void blit(Canvas c,Bitmap b,float x,float y,float alpha){
        if(b==null||alpha<=0)return;int al=Math.round(Math.min(1,alpha)*255);
        if(q()!=1){soft.setAlpha(al);dst.set(x,y,x+800,y+bodyH());c.drawBitmap(b,null,dst,soft);soft.setAlpha(255);return;}
        flat.setAlpha(al);c.drawBitmap(b,Math.round(x),Math.round(y),flat);}
    /** Off this screen (PitRenderer.trim): the looks go (ENGINE_UI_RULES 3-3); never the art itself (a cover may be it). Back
     *  on screen the track shows at once, no fade. */
    @Override void trim(){super.trim();recycle(backS);cur=null;old=null;seen=false;lookAt=-1;trackT=null;panel=false;lyAt=-1;}

    /** A new track (title or artist): its title slides in from the right over SLIDE_MS (not on the first sight). */
    private void track(MediaState.Snapshot m,boolean on){
        String t=on?m.title:"",a=on?m.artist:"";
        if(trackT!=null&&(!t.equals(trackT)||!a.equals(trackA)))trackAt=now;
        trackT=t;trackA=a;
    }
    private String trackT,trackA;private long trackAt=Long.MIN_VALUE/2;
    static final long SLIDE_MS=450;
    /** How far right the title block is now (0 when in place). */
    private float slide(){long d=now-trackAt;return d>=SLIDE_MS||d<0?0:(1-AlbumColor.ease(d/(float)SLIDE_MS))*56;}

    /** Synced lyrics: the title (and play state), the artist · album (and source) in two short lines, then the lyrics
     *  (LyricLayout): the line now large, bold and white (owner 12-10: not the art's or the theme's colour, those are the bar's,
     *  the keys' and the panel's), the ones next to it muted, further ones dim; a gap is ♪. 가사 글씨 (lyricSize) scales both sizes. */
    private void lyrics(Canvas c,MediaState.Snapshot m,boolean playing){
        String st=m.playState>=0?t(playing?"재생 중":"일시정지"):"",src=source(m);
        float sw=st.isEmpty()?0:width(st,12,Typeface.DEFAULT)+12,rw=width(src,11,Typeface.DEFAULT)+12;
        float dx=slide();if(dx>0){c.save();c.clipRect(BL+1,TOP+1,BR-1,TOP+62);c.translate(dx,0);}   // a new track's title slides in
        fitted(c,m.title,BL+16,TOP+28,20,16,BR-BL-32-sw-GEAR_W,WHITE,false);   // B: names regular
        fitted(c,sub(m),BL+16,TOP+50,14,12,BR-BL-32-rw,MUTED,false);
        if(dx>0)c.restore();
        if(!st.isEmpty())text(c,st,ST_X,TOP+27,12,playing?acc:MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);
        text(c,src,BR-16,TOP+50,11,acc,Paint.Align.RIGHT,Typeface.DEFAULT);
        fill(c,BL+16,TOP+62,BR-16,TOP+63,LINE);
        if(panel)return;   // the settings cover the lines
        Lrc l=m.lyrics;long pos=m.lyricMs();   // 가사 싱크 (LyricSync)
        float s=scale(lyricSize)*more();
        if(l.plain)text(c,t("시간 없는 가사 · LRCLIB"),BL+16,INFO_B-10,12,DIM,Paint.Align.LEFT,Typeface.DEFAULT);   // no times: spread over the track, taps step it
        int i=pos<0&&!l.plain?-1:l.shown(Math.max(0,pos));
        lay.pastOne=false;lay.place(l,i,TOP+72,INFO_B-(l.plain?22:6),BR-BL-36,24*s,15*s,12,Typeface.DEFAULT_BOLD,Typeface.DEFAULT);   // a long line no smaller than 12 px; again only when the line changes
        for(int k=0;k<lay.n;k++){int tr=lay.tier[k];   // line by line (owner 12-12: no 노래방 fill)
            text(c,lay.text[k],(BL+BR)/2,lay.y[k],lay.size[k],tr==0?WHITE:tr==1?MUTED:DIM,Paint.Align.CENTER,LyricLayout.face(lay.text[k],tr==0?Typeface.DEFAULT_BOLD:Typeface.DEFAULT,tr==0));}   // 한자 줄: one font
    }
    private final LyricLayout lay=new LyricLayout();
    private static String source(MediaState.Snapshot m){return m.source.length()==0?"MEDIA":m.source;}
    /** No lyrics: the track in large type, over the room the lyrics would have (two lines for a long title). */
    private void big(Canvas c,MediaState.Snapshot m){
        float w=BR-BL-32,k=more(),sz=30*k;String[] tl=wrap(m.title,sz,w);
        boolean al=m.album.length()>0,mt=m.meta.length()>0;   // no album, no year: no line (no gap)
        float h=(tl.length*40+34+(al?32:0)+(mt?26:0))*k,y=(TOP+36+INFO_B)/2-h/2+28*k;   // the block centred in the room under the source line
        float dx=slide();if(dx>0){c.save();c.clipRect(BL+1,TOP+36,BR-1,INFO_B-24);c.translate(dx,0);}   // a new track's slides in
        for(String s:tl){fitted(c,s,BL+16,y,sz,sz,w,WHITE,false);y+=40*k;}
        fitted(c,m.artist.length()==0?"—":m.artist,BL+16,y+6*k,20*k,15,w,MUTED,false);y+=6*k;
        if(al){y+=32*k;fitted(c,m.album,BL+16,y,16*k,13,w,DIM,false);}
        if(mt){y+=26*k;fitted(c,m.meta,BL+16,y,14*k,12,w,DIM,false);}   // 2019 · K-Pop (the phone's iTunes search)
        if(dx>0)c.restore();
        if(m.noLyrics)text(c,t("가사 없음 · LRCLIB"),BL+16,INFO_B-14,12,DIM,Paint.Align.LEFT,Typeface.DEFAULT);   // the phone looked: none (12-11)
        else if(m.lyrics==null&&MediaState.offline!=null)text(c,MediaState.offline,BL+16,INFO_B-14,12,DIM,Paint.Align.LEFT,Typeface.DEFAULT);   // the phone without internet (P1): why there are none yet
    }
    private void nothing(Canvas c){
        text(c,"MEDIA",BL+16,TOP+24,12,BLUE,Paint.Align.LEFT,Typeface.DEFAULT);
        text(c,t("재생 중인 곡 없음"),(BL+BR)/2,232,22,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);
    }
    /** artist · album · year, made once per track (the snapshot's strings stay the same objects while it plays). */
    private String sub(MediaState.Snapshot m){
        if(m.artist==subA&&m.album==subB&&m.year==subC)return sub;
        subA=m.artist;subB=m.album;subC=m.year;String y=m.year;
        StringBuilder b=new StringBuilder(m.artist.length()==0?"—":m.artist);if(m.album.length()>0)b.append(" · ").append(m.album);if(y.length()>0)b.append(" · ").append(y);
        return sub=b.toString();
    }
    private String sub="",subA,subB,subC;

    /** The drive cell (owner 12-12 3rd: in the track's colours, two or three values more): speed and gear large on the left,
     *  then the RPM number and bar, under them boost · oil (the ECU's, Telemetry 1) · coolant · intake. Labels, units, the
     *  divider and the bar's track are in the still (stripStill, the music colour); a frame draws the values (white, bold as
     *  the title) and the bar's fill. Every value is one the engine already has (hscan, oil from the 5 s 22 E001): nothing asked more. */
    static final float SP_X=BL+16,GR_X=BL+120,DIV_X=BL+190,RL=BL+204,LAB_Y=STRIP_T+22,BAR_T=STRIP_T+31,BAR_B=BAR_T+8,
        SUB_Y=STRIP_T+64,VAL_Y=BOT-14;
    static final int[] SUB={Telemetry.BOOST,1,2,Telemetry.INTAKE};
    static final String[] SUB_KO={"부스트","유온","냉각수","흡기"};
    private void stripStill(Canvas c){
        text(c,"km/h",SP_X,LAB_Y,11,acc,Paint.Align.LEFT,Typeface.DEFAULT);text(c,"GEAR",GR_X,LAB_Y,11,acc,Paint.Align.LEFT,Typeface.DEFAULT);   // B: names regular
        fill(c,DIV_X,STRIP_T+12,DIV_X+1,BOT-12,acc&0xffffff|0x60<<24);
        text(c,"rpm",RL,LAB_Y,11,acc,Paint.Align.LEFT,Typeface.DEFAULT);
        face(c,RL,BAR_T,RR,BAR_B,(BAR_B-BAR_T)/2,acc&0xffffff|0x48<<24);
        for(int i=0;i<SUB.length;i++)fitText(c,t(SUB_KO[i])+" "+Telemetry.UNITS[SUB[i]],RL+i*SUB_W,SUB_Y,11,SUB_W-6,acc,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    private void strip(Canvas c){
        Typeface thin=TachoCluster.light();   // B: thin numbers
        text(c,val(0,7,v(7)),SP_X,VAL_Y+1,52,WHITE,Paint.Align.LEFT,thin);
        String g=gear();if(g==null||g.isEmpty())g="—";
        text(c,g,GR_X,VAL_Y+1,g.length()>1?36:52,WHITE,Paint.Align.LEFT,thin);
        float rpm=v(0),max=prof.maxRpm>0?prof.maxRpm:7000,rad=(BAR_B-BAR_T)/2;
        text(c,val(1,0,rpm),RR,LAB_Y+2,20,WHITE,Paint.Align.RIGHT,thin);
        if(!Float.isNaN(rpm))face(c,RL,BAR_T,Math.max(RL+2*rad,RL+(RR-RL)*clamp(rpm/max,0,1)),BAR_B,rad,rpm>=max*.85f?danger():acc);
        ColdRpm.hbar(c,RL,BAR_T,RR,BAR_B,max,4);
        for(int i=0;i<SUB.length;i++)text(c,val(2+i,SUB[i],v(SUB[i])),RL+i*SUB_W,VAL_Y,20*more(),WHITE,Paint.Align.LEFT,thin);
    }
    /** Tiles.text(sig, x), made again only when its digits change (String.format on Dalvik allocates; ENGINE_UI_RULES 3-4). */
    private String val(int k,int sig,float x){
        long key=Tiles.textKey(sig,x);if(vals[k]!=null&&valKeys[k]==key)return vals[k];
        valKeys[k]=key;return vals[k]=Tiles.text(sig,x);
    }
    private final String[] vals=new String[6];private final long[] valKeys=new long[6];

    // ---- 음악 화면 설정 (owner 12-12 3rd): the gear (in the still) opens a window over the lyrics: 가사 싱크 for
    // 모든 곡 and for 이 곡, a row each (LyricSync, synced lyrics only; owner 12-30) and 가사 글씨 (lyricSize, moved here from 설정 → 화면 옵션). Closed: nothing drawn.
    /** The gear's and ⛶'s room right of the play state, the gear's middle. */
    static final float GEAR_W=82,GY=TOP+22;
    /** The window and its rows: 모든 곡's (SA) and 이 곡's (SB) sync buttons (slower, the value between, faster, reset), the four sizes. */
    static final float PX0=BL+10,PY0=TOP+68,PX1=772,PY1=PY0+250,CL_L=PX1-74,CL_T=PY0+6,CL_B=PY0+34,
        SA_T=PY0+50,SA_B=PY0+90,SB_T=PY0+98,SB_B=PY0+138,SL_L=PX0+112,SL_R=PX0+196,FA_L=PX0+280,FA_R=PX0+364,RS_L=PX0+376,RS_R=PX1-16,
        SZ_T=PY0+150,SZ_B=PY0+190,SZ_W=(RS_R-SL_L)/4,CO_T=PY0+198,CO_B=PY0+238,CO_W=(RS_R-SL_L)/2;   // CO: 음악 화면 색 (owner 12-14, M5; 설정 → 화면 옵션 too)
    /** The window is open (a tap on the gear; a tap outside it, 닫기 or leaving the screen closes it). */
    boolean panel;
    /** A setting changed here: the host saves it (VehicleDash: pit_vehicle_ui) or sends it to the car (the phone's Board). */
    static volatile int edited;
    /** What was changed (edited): the phone sends only that, so 모든 곡 never carries the tracks' list along. */
    public static final int SONG=1,ALL=2,SIZE=4,COLOR=8;
    static int takeEdited(){int e=edited;edited=0;return e;}
    static boolean consumeEdited(){return takeEdited()!=0;}
    private void gear(Canvas c,float x,float y,float z){
        ring(c,x,y,5.5f*z,2*z,acc);   // B: a thin ring gear (the header's)
        for(int k=0;k<8;k++){double a=k*Math.PI/4+Math.PI/8;float cx=(float)Math.cos(a)*z,cy=(float)Math.sin(a)*z;line(c,x+cx*7,y+cy*7,x+cx*10.5f,y+cy*10.5f,2.4f*z,acc);}
    }
    private static boolean in(float x,float y,float l,float t,float r,float b){return x>=l-4&&x<=r+4&&y>=t-4&&y<=b+4;}
    private boolean syncs(MediaState.Snapshot m){return m!=null&&m.title.length()>0&&m.lyrics!=null&&!m.lyrics.plain;}
    private boolean panelTap(float x,float y){
        MediaState.Snapshot m=music;int d=holdDir(x,y);if(d!=0){step(d);return true;}
        x=wx(x);y=wy(y);   // the window's own places
        if(!in(x,y,PX0,PY0,PX1,PY1)||in(x,y,CL_L,CL_T,PX1-10,CL_B)){panel=false;return true;}
        if(syncs(m)&&LyricSync.allOn&&in(x,y,RS_L,SA_T,RS_R,SA_B)){LyricSync.setAll(0);edited|=ALL;return true;}   // each row its own only
        if(syncs(m)&&in(x,y,RS_L,SB_T,RS_R,SB_B)){LyricSync.set(LyricSync.key(m),0);edited|=SONG;return true;}
        if(y>=SZ_T-4&&y<=SZ_B+4&&x>=SL_L&&x<=RS_R){lyricSize=Math.max(0,Math.min(SCALE.length-1,(int)((x-SL_L)/SZ_W)));edited|=SIZE;}
        if(y>=CO_T-4&&y<=CO_B+4&&x>=SL_L&&x<=RS_R){AlbumColor.on=x<SL_L+CO_W;edited|=COLOR;}   // 앨범 아트 · 테마 (lyric_color)
        return true;
    }
    /** -1 / +1: the finger is on 이 곡's 느리게 / 빠르게, -2 / +2: on 모든 곡's (the host repeats step while it stays, 길게 누르면 계속); 0 elsewhere. */
    int holdDir(float x,float y){
        if(!panel||!syncs(music))return 0;x=wx(x);y=wy(y);
        if(LyricSync.allOn&&in(x,y,SL_L,SA_T,SL_R,SA_B))return -2;if(LyricSync.allOn&&in(x,y,FA_L,SA_T,FA_R,SA_B))return 2;
        return in(x,y,SL_L,SB_T,SL_R,SB_B)?-1:in(x,y,FA_L,SB_T,FA_R,SB_B)?1:0;
    }
    /** The lyrics half a second earlier (+) or later (-): 1 on this track, 2 on every one. */
    void step(int d){MediaState.Snapshot m=music;if(!syncs(m))return;
        if(d==2||d==-2){LyricSync.setAll(LyricSync.all()+d/2*LyricSync.STEP);edited|=ALL;return;}
        String k=LyricSync.key(m);LyricSync.set(k,LyricSync.get(k)+d*LyricSync.STEP);edited|=SONG;}
    private void panel(Canvas c,MediaState.Snapshot m){
        face(c,PX0,PY0,PX1,PY1,Look.R_WIN,Look.mix(Look.S1,acc,.08f));   // B: a round window, no frame; pill keys and choices
        String line=null;if(syncs(m)&&!port()){int i=m.lyrics.shown(m.lyricMs());line=i<0||m.lyrics.line[i].length()==0?"♪":m.lyrics.line[i];}   // the window lies on the lyrics: the line now in its title's place, to set the timing by
        if(line!=null)fitted(c,line,PX0+16,PY0+25,14,12,CL_L-PX0-28,WHITE,false);
        else text(c,t("음악 화면 설정"),PX0+16,PY0+25,14,WHITE,Paint.Align.LEFT,Typeface.DEFAULT);
        face(c,CL_L,CL_T,PX1-10,CL_B,(CL_B-CL_T)/2,Look.S3);text(c,t("닫기"),(CL_L+PX1-10)/2,CL_B-9,12,WHITE,Paint.Align.CENTER,Typeface.DEFAULT);
        fill(c,PX0+16,PY0+42,PX1-16,PY0+43,LINE);
        boolean on=syncs(m),every=on&&LyricSync.allOn;int all=LyricSync.all(),song=on?LyricSync.get(LyricSync.key(m)):0;
        text(c,t(LyricSync.allOn?"가사 싱크":"차 업데이트 필요"),PX0+16,SA_T+15,11,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        text(c,t("모든 곡"),PX0+16,SA_T+33,14,every?WHITE:DIM,Paint.Align.LEFT,Typeface.DEFAULT);
        syncRow(c,SA_T,every,LyricSync.allOn?LyricSync.text(all):"—");
        text(c,t("이 곡"),PX0+16,SB_T+17,14,on?WHITE:DIM,Paint.Align.LEFT,Typeface.DEFAULT);
        if(!on)text(c,t("시간 가사 없음"),PX0+16,SB_T+34,11,DIM,Paint.Align.LEFT,Typeface.DEFAULT);
        else if(all!=0&&song!=0)text(c,t("합계")+" "+LyricSync.text(all+song),PX0+16,SB_T+34,11,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        syncRow(c,SB_T,on,on?LyricSync.text(song):"—");
        text(c,t("가사 글씨"),PX0+16,SZ_T+25,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        int sel=LyricLayout.clean(lyricSize);
        pills(c,FloatSettings.SIZES,sel,SZ_T,SZ_B,SZ_W);   // SIZES has SCALE's 4: no array a frame (ENGINE_UI_RULES 3-4)
        text(c,t("음악 화면 색"),PX0+16,CO_T+25,13,MUTED,Paint.Align.LEFT,Typeface.DEFAULT);
        pills(c,SettingsLayout.LYR_COLORS,AlbumColor.on?0:1,CO_T,CO_B,CO_W);
    }
    /** One 가사 싱크 row: 느리게, the value, 빠르게, 초기화. */
    private void syncRow(Canvas c,float y,boolean on,String value){
        float b=y+SB_B-SB_T;int ink=on?WHITE:DIM;
        face(c,SL_L,y,SL_R,b,Look.R_BTN,Look.S3);text(c,t("느리게"),(SL_L+SL_R)/2,b-15,13,ink,Paint.Align.CENTER,Typeface.DEFAULT);
        face(c,FA_L,y,FA_R,b,Look.R_BTN,Look.S3);text(c,t("빠르게"),(FA_L+FA_R)/2,b-15,13,ink,Paint.Align.CENTER,Typeface.DEFAULT);
        face(c,RS_L,y,RS_R,b,Look.R_BTN,Look.S2);text(c,t("초기화"),(RS_L+RS_R)/2,b-15,12,on?MUTED:DIM,Paint.Align.CENTER,Typeface.DEFAULT);
        text(c,value,(SL_R+FA_L)/2,b-12,20,ink,Paint.Align.CENTER,TachoCluster.light());
    }
    /** Choices side by side from SL_L, w apart (PitRenderer.drawSeg in B): one grey track, the chosen one a filled pill. */
    private void pills(Canvas c,String[] names,int pick,float t,float b,float w){
        int n=names.length;face(c,SL_L-3,t-3,SL_L+n*w-6+3,b+3,Look.R_BTN,Look.S2);
        for(int i=0;i<n;i++){float l=SL_L+i*w,r=l+w-6;boolean s=i==pick;
            if(s)face(c,l,t,r,b,Look.R_BTN-2,acc);
            fitText(c,t(names[i]),(l+r)/2,b-15,13,r-l-8,s?ink(acc):MUTED,Paint.Align.CENTER,s?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);}
    }

    private final RectF cellRect=new RectF();
    private void fitted(Canvas c,String s,float x,float y,float size,float min,float w,int color,boolean bold){fitted(c,s,x,y,size,min,w,color,bold,Paint.Align.LEFT);}
    /** One line in w: shrunk down to min, then ended in …. */
    private void fitted(Canvas c,String s,float x,float y,float size,float min,float w,int color,boolean bold,Paint.Align a){
        Typeface f=bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT;float sz=size;
        while(sz>min&&width(s,sz,f)>w)sz--;
        text(c,cut(s,sz,f,w),x,y,sz,color,a,f);
    }
    private String cut(String s,float size,Typeface f,float w){
        if(width(s,size,f)<=w)return s;
        int lo=0,hi=s.length();while(lo<hi){int m=(lo+hi+1)/2;if(width(s.substring(0,m)+"…",size,f)<=w)lo=m;else hi=m-1;}
        return s.substring(0,lo).trim()+"…";
    }
    /** A title in at most two lines at size: broken at the last space that fits (else by characters), the rest ellipsised by fitted. */
    String[] wrap(String s,float size,float w){
        Typeface f=Typeface.DEFAULT;if(width(s,size,f)<=w)return new String[]{s};   // B: the title regular
        int lo=1,hi=s.length();while(lo<hi){int m=(lo+hi+1)/2;if(width(s.substring(0,m),size,f)<=w)lo=m;else hi=m-1;}
        int cut=s.lastIndexOf(' ',lo);if(cut<lo/2)cut=lo;
        return new String[]{s.substring(0,cut).trim(),s.substring(cut).trim()};
    }

    // ---- 폰 세로 (owner 12-24, 나: 가사 먼저): the page in the phone's own shape, one drawing with no pieces: a small cover with the
    // track beside it, the lyrics as large as in 전체 화면, the drive's seven values in one cell, the position bar, and at the
    // thumb [⛶ ◀◀ ▶ ▶▶ gear]. Without lyrics the cover takes the lyrics' room (edge to edge where it fits), then the names
    // grow (owner: no card added to fill). 전체 화면 upright keeps ⛶ and the gear in the same places, the bar between them.
    /** The margin, the gap, the foot over the page dots, ⛶'s and the gear's half width, a face's corner; the small cover; the values' cell; the row's least height. */
    static final float PM=24,PG=14,FOOT=30,HALF=54,RC=22,CT=66,CS=136,STRIP=142,KH=112;
    /** The row's height as last drawn (taller without lyrics on a tall phone), and its top. */
    private static float kh=KH;
    private static float rowT(){return 52+bodyH-FOOT-kh;}
    /** The lyrics' foot as last drawn; what col() fades by (1: not). */
    private float lyB,ta=1;
    /** The lyrics' arrangement is on, and since when (-1: not seen yet, shown at once). It turns once, over LY_MS, when a track's
     *  lyrics come late: the cover shrinks to its corner while the names go and the lyrics come. A new track keeps it up to
     *  HOLD_MS while the phone still looks, so two songs with lyrics never show the large cover between them. */
    private boolean lyOn;private long lyAt=-1;
    static final long LY_MS=350,HOLD_MS=2500;
    private void arrange(MediaState.Snapshot m,boolean on){
        boolean ly=on&&(m.lyrics!=null||lyOn&&now-trackAt<HOLD_MS&&!m.noLyrics&&MediaState.offline==null);
        if(lyAt<0){lyOn=ly;lyAt=0;}
        else if(ly!=lyOn){lyOn=ly;lyAt=now-Math.max(0,LY_MS-(now-lyAt));}   // turned back midway: from where it is
        fit(m,on);kh=KH+(bigKh-KH)*(1-turn());
    }
    /** 0 the large cover .. 1 the lyrics. */
    private float turn(){float e=AlbumColor.ease(clamp((now-lyAt)/(float)LY_MS,0,1));return lyOn?e:1-e;}
    /** Where the position bar is (연결 끊김 goes on it: Board), 0 under the settings window. */
    float barY(){return !port()||panel?0:full||keyN==0?rowT()+kh/2:rowT()-34;}
    /** From the row's top up to the values' cell: the bar's line, or a gap when the bar is in the row (no media keys). */
    private float barH(){return keyN==0?PG:68;}
    private void page(Canvas c,MediaState.Snapshot m,boolean on,float f){
        Bitmap a=on?artwork:null;float e=turn(),n=1-e,dx=slide(),strip=rowT()-barH()-STRIP,z1=full?44*uk:CS,y1=full?58:CT;
        float x=bigX*n+PM*e,y=bigY*n+y1*e,z=bigZ*n+z1*e,rad=bigZ==800?RC*e:RC;if(full)rad=Math.min(rad,8*uk+RC*n);
        if(f<1&&old!=null&&old.art!=null&&!old.art.isRecycled())cover(c,old.art,x,y,z,rad);
        soft.setAlpha(Math.round(f*255));if(z>=60)cover(c,a,x,y,z,rad);soft.setAlpha(255);
        lyB=panel?panelTop()-6:full?rowT()-PG:strip-PG;
        if(e<.5f){ta=1-2*e;names(c,m,on,dx);}
        else{ta=2*e-1;float l=PM+z1+(full?14:20),w=800-PM-l,top=full?lyTop():CT+CS+18;
            if(dx>0){c.save();c.clipRect(l-2,53,800,y1+z1);c.translate(dx,0);}
            if(full){fitted(c,m.title,l,58+19*uk,20*uk,15*uk,w,WHITE,false);fitted(c,sub(m),l,58+39*uk,14*uk,12*uk,w,MUTED,false);}
            else{fitted(c,m.title,l,CT+44,40,30,w,WHITE,false);fitted(c,sub(m),l,CT+84,27,22,w,MUTED,false);}
            if(dx>0)c.restore();
            if(!full){text(c,source(m),l,CT+122,21,acc,Paint.Align.LEFT,Typeface.DEFAULT);
                if(m.playState>=0)text(c,t(m.playState==1?"재생 중":"일시정지"),800-PM,CT+122,21,m.playState==1?acc:MUTED,Paint.Align.RIGHT,Typeface.DEFAULT);}
            if(m.lyrics!=null&&lyB-top>=60)lines(c,m,top,lyB);}
        ta=1;
        if(!panel){if(!full)values(c,strip);row(c,m,on);}
        window(c,m,on);
    }
    /** The large cover's place and the names' size, made again only when what they are made of changes (wrap() allocates). */
    private float bigX,bigY,bigZ,bigG,bigKh=KH,bigNames;private String[] bigT;private String fT,fA,fM,fW;private int fKey=-1;
    private void fit(MediaState.Snapshot m,boolean on){
        String ti=on?m.title:"",al=on?m.album:"",me=on?m.meta:"",why=!on?null:m.noLyrics?t("가사 없음 · LRCLIB"):MediaState.offline;int key=((bodyH*4+keyN)*2+(full?1:0))*2+(on?1:0);
        if(key==fKey&&ti.equals(fT)&&al.equals(fA)&&me.equals(fM)&&(why==null?fW==null:why.equals(fW)))return;
        fKey=key;fT=ti;fA=al;fM=me;fW=why;
        float foot=52+bodyH-FOOT-barH()-STRIP-PG;   // the room's foot, less the row
        bigG=1.5f;bigKh=KH+clamp((foot-KH-852-namesH()-44)/2,0,56);float bot=foot-bigKh+(full?barH()+STRIP:0);   // ⛶ and the gear where the page has them
        while(bigG>1&&bot-CT-namesH()-44<752)bigG-=.05f;
        float h=namesH()+20,air=bot-52-h-800;boolean edge=air>=24;bigZ=edge?800:Math.max(0,Math.min(752,bot-CT-h));
        float pad=edge?air/2:Math.max(0,bot-CT-h-bigZ)/3;bigX=400-bigZ/2;bigY=edge?52:CT+pad;bigNames=bigY+bigZ+20+pad*(edge?.8f:1);
    }
    /** The names' height at bigG, their rows broken for it. */
    private float namesH(){
        if((fKey&1)==0)return 64*bigG;bigT=wrap(fT,48*bigG,752);
        return bigG*(bigT.length*58+52+(fA.isEmpty()?0:36)+(fM.isEmpty()?0:34)+(fW==null?0:32));}
    /** A row ending at y would be cut by the settings window. */
    private boolean under(float y){return panel&&y>lyB;}
    private void names(Canvas c,MediaState.Snapshot m,boolean on,float dx){
        float g=bigG,y=bigNames;
        if(!on){text(c,t("재생 중인 곡 없음"),400,y+44*g,38*g,MUTED,Paint.Align.CENTER,Typeface.DEFAULT);return;}
        for(String q:bigT){if(under(y+58*g))return;fitted(c,q,PM+dx,y+46*g,48*g,48*g,752,WHITE,false);y+=58*g;}
        if(under(y+52*g))return;
        fitted(c,m.artist.length()==0?"—":m.artist,PM+dx,y+38*g,32*g,24,752,MUTED,false);y+=52*g;
        if(under(y+34*g))return;
        if(!fA.isEmpty()){fitted(c,fA,PM+dx,y+26*g,25*g,21,752,DIM,false);y+=36*g;}
        if(under(y+32*g))return;
        if(!fM.isEmpty()){fitted(c,fM,PM+dx,y+24*g,23*g,20,752,DIM,false);y+=34*g;}
        if(fW!=null&&!under(y+30*g))text(c,fW,PM,y+24*g,20*g,DIM,Paint.Align.LEFT,Typeface.DEFAULT);
    }
    /** ⛶ at the left thumb, the gear at the right, between them the keys (the page) or the position bar (전체 화면, no keys). */
    private void row(Canvas c,MediaState.Snapshot m,boolean on){
        float t=rowT(),b=t+kh;int face=Look.S3&0xffffff|0x70<<24;
        face(c,PM,t,PM+2*HALF,b,RC,face);corners(c,ex(),gy(),1.9f,!full);
        face(c,800-PM-2*HALF,t,800-PM,b,RC,face);gear(c,gx(),gy(),1.9f);
        boolean in=full||keyN==0;float l=in?PM+2*HALF+PG+10:PM;progress(c,m,on,l,800-l,barY());
        if(full)return;
        for(int i=0;i<keyN;i++){int cmd=cmd(i);float[] e=kx(i);boolean down=i==pressed&&now-pressedAt<250&&now>=pressedAt;
            face(c,e[0],t,e[1],b,RC,down?cmd==0?Look.mix(acc,Look.BG,.3f):Look.mix(Look.S3,acc,.3f):cmd==0?acc|0xff000000:Look.S3&0xffffff|0xc0<<24);
            key(c,cmd,m,on&&m.playState==1,(e[0]+e[1])/2,(t+b)/2,1.9f);}
    }
    private void progress(Canvas c,MediaState.Snapshot m,boolean on,float l,float rr,float y){
        long pos=on?m.nowMs():-1,dur=on?m.durationMs:-1;Typeface th=TachoCluster.light();String a=MediaState.time(pos),b=MediaState.time(dur);
        text(c,a,l,y+9,26,WHITE,Paint.Align.LEFT,th);text(c,b,rr,y+9,26,MUTED,Paint.Align.RIGHT,th);
        float x=l+width(a,26,th)+16,z=rr-width(b,26,th)-16;face(c,x,y-4,z,y+4,4,Look.S3);
        if(pos>=0&&dur>0)face(c,x,y-4,Math.max(x+8,x+(z-x)*Math.min(1f,pos/(float)dur)),y+4,4,acc);
    }
    /** strip()'s seven values in one cell: speed and gear, then rpm with its bar over the four. */
    private void values(Canvas c,float t){
        Typeface th=TachoCluster.light();float b=t+STRIP;face(c,PM,t,800-PM,b,RC,fillNow&0xffffff|SEE<<24);
        text(c,"km/h",PM+18,t+34,20,acc,Paint.Align.LEFT,Typeface.DEFAULT);text(c,val(0,7,v(7)),PM+18,b-22,84,WHITE,Paint.Align.LEFT,th);
        String g=gear();if(g==null||g.isEmpty())g="—";text(c,"GEAR",PM+194,t+34,20,acc,Paint.Align.LEFT,Typeface.DEFAULT);text(c,g,PM+194,b-22,g.length()>1?58:84,WHITE,Paint.Align.LEFT,th);
        float l=PM+286,rr=800-PM-18,w=(rr-l)/4,rpm=v(0),max=prof.maxRpm>0?prof.maxRpm:7000;
        text(c,"rpm",l,t+34,20,acc,Paint.Align.LEFT,Typeface.DEFAULT);text(c,val(1,0,rpm),rr,t+36,34,WHITE,Paint.Align.RIGHT,th);
        face(c,l,t+48,rr,t+60,6,acc&0xffffff|0x48<<24);if(!Float.isNaN(rpm))face(c,l,t+48,Math.max(l+12,l+(rr-l)*clamp(rpm/max,0,1)),t+60,6,rpm>=max*.85f?danger():acc);ColdRpm.hbar(c,l,t+48,rr,t+60,max,6);
        for(int i=0;i<SUB.length;i++){fitText(c,t(SUB_KO[i])+" "+Telemetry.UNITS[SUB[i]],l+i*w,t+88,19,w-8,acc,Paint.Align.LEFT,Typeface.DEFAULT);text(c,val(2+i,SUB[i],v(SUB[i])),l+i*w,b-18,34,WHITE,Paint.Align.LEFT,th);}
    }
}
