package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** N앰프 (from upstream e06f4977 · c62ab394): a player face with the music session's waveform and 32-band spectrum
 *  (AmpCapture: the Visualizer on the stock player's session only), the iPod's play order or the USB titles (AmpLibrary), and ten
 *  read-only vehicle sliders. Transport keys go to the active stock player (VehicleDash.requestMedia). On the PD: the oil
 *  slider is the ECU oil temperature, power and torque are the computed ones; no wheel preview (the PD's TUNE wheel is
 *  not read); TCS / ESC / ABS keys show the PD's OFF / warning lamps (Telemetry: no control activity on the PD). */
final class NAmpCluster extends ClusterKit {
    private static final int HI=0xff75758e,LO=0xff161626,
            LIGHT=0xfff1f0e3,GOLD=0xffe4b95a,GREEN=0xff00f414,INK=0xff1a1c2a;
    /** 모습 (owner 12-23): 0 this face, 1-5 AmpFaces'; film: the picture each of those shows. Kept as one number, namp_look:
     *  the look, then 4 bits a look for how far its picture is from the first one (so 0 is all as delivered). */
    static int style;static final int LOOKS=AmpFaces.NAMES.length;
    static final int[] film=AmpFaces.FIRST.clone();
    static int look(){int v=style;for(int i=1;i<LOOKS;i++)v|=stepped(film[i],-AmpFaces.FIRST[i],AmpFaces.FILMS)<<(4*i-1);return v;}
    static void look(int v){
        if(v<0||(v&7)>=LOOKS)v=0;
        style=v&7;for(int i=1;i<LOOKS;i++){int k=v>>(4*i-1)&15;film[i]=(AmpFaces.FIRST[i]+(k<AmpFaces.FILMS?k:0))%AmpFaces.FILMS;}
    }
    final AmpFaces faces=new AmpFaces(this);
    private int listStyle;private long lookUntil,filmUntil;
    static final int[] SIGNAL={0,7,9,10,Telemetry.BOOST,Telemetry.POWER,Telemetry.TORQUE,Telemetry.OIL_ECU,2,Telemetry.INTAKE};
    private static final String[] LABEL={"RPM","km/h","GAS","BRK","BST","PS","N·m","OIL","ECT","IAT"};
    private final float[] maxima=new float[SIGNAL.length];
    private int gauge;
    private boolean peak;
    NAmpCluster(){resetPeaks();}
    private void resetPeaks(){java.util.Arrays.fill(maxima,Float.NaN);}
    private static final int[] PALETTE={0xff15e738,0xff43f038,0xff71fd24,0xffa2fe14,0xffcdf714,0xfff3ee09,
            0xffffcd08,0xffff9b10,0xffff7213,0xffff5016,0xffff3314,0xffff1514};
    final float[] levels=new float[32],caps=new float[32],wave=new float[AmpSpectrum.SAMPLES];
    private final String[] history=new String[12],times=new String[12];
    int rate;
    private int count,pressed=-1;
    static final int NONE=9;
    /** A transport key: -1 previous, 0 play / pause, 1 next (VehicleDash.requestMedia after clusterTap), NONE. */
    private static int cmd=NONE;
    private long lift,movingUntil;
    private String source="",titleLine="";String last="",lastArtist="",time="",duration="";
    private long second=Long.MIN_VALUE,total=Long.MIN_VALUE,position=-1;
    private boolean remaining,scope=true;boolean playing,eq=true,playlist=true;
    private float fall=1;
    /** The bars' and the waveform's height, -1 to 1: a finger up / down on the picture (gain), its slider only where there is no volume. */
    private float sensitivity,gainFrom;private long gainUntil;
    /** The finger down now moves the height: the rest of its way is no swipe (VehicleDash). */
    boolean gaining;
    /** The car's volume on this face (from upstream 310a875b), as 카오디오's knob: VOLUME_KNOB on and the service answering; volume 0-45, -1 VOL —. */
    boolean knob;int volume=-1;
    private final boolean sample=Example.on();   // the screen list's own copy
    private int volShown=-1;private String volText="VOL —";
    boolean vol(){return sample?SettingsLayout.VOLUME_KNOB&&!phone:knob;}
    int level(){return sample?18:volume;}
    String volText(){int v=level();if(v!=volShown){volShown=v;volText="VOL "+(v<0?"—":Integer.toString(v));}return volText;}
    /** Where a finger takes the volume ({l, t, r, b}), or null: the whole gesture is the volume's (KnobDrag.slide). */
    float[] volBox(){return !vol()?null:style==0?VOL_BOX:faces.volBox(style);}
    private static final float[] VOL_BOX={187,148,316,181};
    /** A finger down at (downX, downY) now at (x, y): up / down on the bars or the waveform sets their height. */
    boolean gain(float downX,float downY,float x,float y){
        if(!gaining){
            if(style!=0||!onPicture(downX,downY)||Math.abs(y-downY)<12||Math.abs(y-downY)<1.5f*Math.abs(x-downX))return false;
            gaining=true;gainFrom=sensitivity;
        }
        sensitivity=clamp(gainFrom+(downY-y)/80,-1,1);gainUntil=now+1200;return true;
    }
    private boolean onPicture(float x,float y){
        shape();
        if(!playlist&&(ey>0?y>=pt:x>=pl))return y>=pt+36&&y<pb-(status>=0?97:67);
        return x<185&&y>=134&&y<=176||!eq&&x>=15&&x<=473+wx&&y>=294&&y<=467+eh;
    }
    AmpSpectrum spectrum;

    @Override boolean showsMusic(){return true;}
    @Override boolean ownsMediaToggle(){return true;}
    @Override void trim(){
        // out of sight: the picture and the readers' data go; the peaks, the tracks played and what is picked stay (from upstream 4b9485ce)
        super.trim();faces.trim();face=recycle(face);spectrum=null;queue=null;playing=false;movingUntil=0;position=-1;rate=rowCount=0;cmd=NONE;resetList();
    }
    static int consume(){int action=cmd;cmd=NONE;return action;}
    int session(){return playing?AmpSpectrum.session(source):0;}

    private void update(){
        String input=music==null?"":music.source;
        String title=music==null?"":music.title;
        String artist=music==null?"":music.artist;
        if(!source.equals(input)){
            source=input;last=lastArtist=titleLine="";count=0;queue=null;
            movingUntil=0;position=-1;resetList();
        }
        if(!last.equals(title)||!lastArtist.equals(artist)){
            if(!last.isEmpty()&&(!last.equals(title)||!artist.isEmpty()&&!lastArtist.isEmpty())){
                System.arraycopy(history,0,history,1,history.length-1);
                System.arraycopy(times,0,times,1,times.length-1);times[0]=duration;
                history[0]=titleLine;count=Math.min(history.length,count+1);
            }
            if(!last.equals(title)){resetList();movingUntil=0;position=-1;}
            last=title;lastArtist=artist;
            titleLine=artist.isEmpty()?title:artist+" - "+title;
        }
        long pos=music==null?-1:music.positionMs,len=music==null?-1:music.durationMs;
        if(music==null||music.playState>=0||pos<position)movingUntil=0;
        else if(position>=0&&pos>position&&music.timeAgeMs>=0)movingUntil=now+1600-music.timeAgeMs;
        position=pos;
        // Bluetooth: MediaState judges by the position, not the stock flag (climbing = playing, two reports at one place =
        // paused, at once). Past the end while it still climbs: the length is the track before's (from upstream afe7f018).
        playing=music!=null&&(music.playState==1||now<movingUntil)&&(len<=0||pos<len||pos>len&&music.playState==1&&"Bluetooth".equals(source));
        long secs=pos<0?-1:(remaining&&len>0?Math.max(0,len-pos):pos)/1000;
        if(second!=secs){second=secs;time=secs<0?"--:--":(secs<600?"0":"")+MediaState.time(secs*1000);}
        if(total!=len){total=len;duration=len>0?MediaState.time(len):"--:--";}
        if(spectrum!=null)spectrum.fall=fall;
        rate=spectrum!=null&&session()==spectrum.session?spectrum.copy(levels,caps,wave,now):0;
    }

    /** A phone's shape (ClusterKit.ex, ey; Shapes): lying down the player and the equalizer are wx wider and the list has the rest; upright
     *  the list stands under them, the equalizer eh taller. The list's window is (pl, pt) - (pr, pb); on the car as upstream drew it. */
    private int wx,eh,pl=487,pt=54,pr=798,pb=478;
    private void shape(){
        boolean up=ey>0;wx=up?0:Math.max(0,(int)ex/2);eh=up?(int)Math.max(0,Math.min(ey*.4f,ey-180)):0;
        pl=up?2:487+wx;pr=up?486:798+Math.max(0,(int)ex);pt=up?480+eh:54;pb=478+(int)ey;
    }
    private int listRows(){return Math.max(2,VISIBLE_ROWS+(pb-pt-424)/ROW_HEIGHT);}   // two fit the shortest window (a tablet upright)
    private float keyX(int i){return pl+13+i*(pr-pl-21)/5f;}
    // The fixed face is printed once at the native head-unit resolution.
    private android.graphics.Bitmap face;private boolean faceVol;
    private static final int EDGE=0xff08080f,RIM=0xff64647c,STEEL=0xffb6c2cb,
            WHITE=0xffe5ecf5,SHADE=0xff687789,BLUE=0xff0000ce;
    private void gradient(Canvas c,int l,int y,int r,int b,int a,int z){
        p.setShader(new android.graphics.LinearGradient(0,y,0,b,a,z,android.graphics.Shader.TileMode.CLAMP));
        fill(c,l,y,r,b,0xffffffff);
        p.setShader(null);
    }
    private void rim(Canvas c,int l,int y,int r,int b,int light,int dark){
        fill(c,l,y,r,y+1,light);fill(c,l,y,l+1,b,light);
        fill(c,l+1,b-1,r,b,dark);fill(c,r-1,y+1,r,b,dark);
    }
    private void well(Canvas c,int l,int y,int r,int b){
        rim(c,l-1,y-1,r+1,b+1,EDGE,RIM);
        rim(c,l,y,r,b,LO,0xff4d4d61);
        fill(c,l+1,y+1,r-1,b-1,0xff000000);
    }
    private void stripe(Canvas c,int l,int y,int r,boolean active){
        fill(c,l-2,y-2,r+2,y+9,EDGE);
        fill(c,l,y,r,y+7,active?0xffb39651:0xff6b5b3c);
        fill(c,l,y,r,y+2,active?0xffffffd3:0xffc2ab75);
        fill(c,l,y+2,r,y+4,active?0xffffdc81:0xff958058);
        fill(c,l+1,y+5,r-1,y+6,active?0xffe2bf69:0xff837046);
    }
    private void window(Canvas c,int l,int y,int r,int b,String label,boolean active){
        gradient(c,l,y,r,b,0xff3f3e55,0xff27273e);
        rim(c,l,y,r,b,0xff8a889a,EDGE);
        rim(c,l+2,y+2,r-2,b-2,0xff55536a,LO);
        fill(c,l+5,y+5,r-5,y+24,0xff26253c);
        int mid=(l+r)/2,w=(int)width(label,15,Typeface.DEFAULT_BOLD)/2+10;
        stripe(c,l+(active?32:10),y+10,mid-w,active);
        stripe(c,mid+w,y+10,r-(active?54:22),active);
        bold(c,label,mid,y+20,15,active?WHITE:0xffacaabd,Paint.Align.CENTER);
        if(active){
            line(c,l+10,y+17,l+15,y+9,2,GOLD);line(c,l+15,y+9,l+20,y+20,2,GOLD);
            line(c,l+20,y+20,l+25,y+12,2,GOLD);
            fill(c,r-48,y+15,r-38,y+18,GOLD);
            rim(c,r-32,y+10,r-22,y+19,GOLD,0xff896131);
        }
        line(c,r-16,y+10,r-8,y+18,2,GOLD);line(c,r-16,y+18,r-8,y+10,2,GOLD);
    }
    private void metal(Canvas c,int l,int y,int r,int b,boolean down){
        fill(c,l-1,y-1,r+1,b+1,EDGE);
        fill(c,l,y,r,b,down?SHADE:STEEL);
        rim(c,l,y,r,b,down?LO:WHITE,down?WHITE:0xff5c6578);
        rim(c,l+1,y+1,r-1,b-1,down?INK:0xffeef5fb,down?RIM:0xff798698);
        fill(c,l+3,b-4,r-3,b-2,down?LO:0xff9cabb9);
    }
    private void button(Canvas c,int x,int y,int w,int h,String name,boolean led){
        metal(c,x,y,x+w,y+h,false);
        if(led)fill(c,x+5,y+h/2-3,x+13,y+h/2+3,0xff0b221b);
        bold(c,name,x+w/2+(led?6:0),y+h/2+4,12,0xff253346,Paint.Align.CENTER);
    }
    private void indicator(Canvas c,int x,int y,boolean on){
        fill(c,x,y,x+6,y+4,on?GREEN:0xff115f22);
    }
    private void printFace(Canvas c){
        fill(c,0,52,800+Math.max(0,ex),480+ey,EDGE);
        window(c,2,54,486+wx,265,"‹  NAMP (beta)  ›",true);   // ‹ ›: its halves step the look
        window(c,2,266,486+wx,478+eh,"NAMP  EQUALIZER",false);
        window(c,pl,pt,pr,pb,"NAMP  PLAYLIST",false);
        well(c,18,93,183,169);
        well(c,193,94,469+wx,119);
        well(c,193,126,256,147);well(c,291,126,327,147);
        bold(c,"SRC",261,142,12,WHITE,Paint.Align.LEFT);
        bold(c,"kHz",332,142,12,WHITE,Paint.Align.LEFT);
        if(vol())well(c,378,126,469,147);
        else{bold(c,"mono",376+wx,141,13,HI,Paint.Align.LEFT);
            // The source widget carries no bitrate or channel count.
            bold(c,"stereo",421+wx,141,14,HI,Paint.Align.LEFT);}
        for(int j=0;j<5;j++)bold(c,"OAITV".substring(j,j+1),27,106+14*j,10,HI,Paint.Align.CENTER);
        for(int i=0;i<38;i++)for(int j=0;j<7;j++)fill(c,41+3.55f*i,141+4*j,42+3.55f*i,142+4*j,0xff17331b);
        well(c,194,160,311,168);well(c,323,160,373,168);
        button(c,385+wx,155,43,19,"EQ",true);button(c,430+wx,155,40,19,"PL",true);
        well(c,29,183,465+wx,200);fill(c,31,185,463+wx,198,0xff202033);
        for(int i=phone?5:0;i<6;i++)transport(c,i,false);
        button(c,292+wx,217,76,22,"SHUFFLE",true);
        button(c,371+wx,217,44,22,"",true);
        rim(c,387+wx,223,408+wx,234,INK,INK);
        line(c,395+wx,220,399+wx,223,2,INK);line(c,395+wx,226,399+wx,223,2,INK);
        badge(c);
        button(c,16,301,57,22,"LIVE",true);button(c,77,301,60,22,"PEAK",true);
        button(c,391+wx,301,77,22,"RESET",false);
        well(c,149,297,379+wx,327);
        for(int j=0;j<=4;j++){
            int y=345+j*(20+eh/4);
            fill(c,19,y,469+wx,y+1,0xff565568);
        }
        for(int k=0;k<SIGNAL.length;k++){
            int x=sliderX(k),hw=21+wx/20;
            well(c,x-6,335,x+6,436+eh);
            fill(c,x-3,337,x+3,434+eh,0xffb29514);
            fill(c,x-2,337,x+2,434+eh,0xffffdc05);
            fill(c,x-1,337,x,434+eh,0xfffff05d);
            well(c,x-hw,439+eh,x+hw,458+eh);
        }
        well(c,pl+14,pt+36,pr-20,pb-64);
        well(c,pr-18,pt+36,pr-5,pb-64);fill(c,pr-17,pt+38,pr-6,pb-65,0xff35344b);
    }
    @Override protected void stillPart(Canvas c){printFace(c);}
    private void badge(Canvas c){   // the N mark (no StartupBadge here)
        rim(c,446+wx,220,482+wx,238,STEEL,EDGE);
        bold(c,"N",464+wx,235,15,STEEL,Paint.Align.CENTER);
    }
    private int sliderX(int k){return 37+wx/20+(46+wx/10)*k;}
    private void triangle(Canvas c,int x,int y,int dir,int ink){
        for(int j=0;j<8;j++){
            int a=dir>0?x+2*j:x-2*j-2;
            fill(c,a,y-8+j,a+2,y+8-j,ink);
        }
    }
    private void transport(Canvas c,int i,boolean down){
        int l=i==5?241:29+i*40;
        metal(c,l,213,l+39,244,down);
        int x=l+20+(down?1:0),y=228+(down?1:0);
        if(i==0||i==4){
            if(i==0)triangle(c,x+8,y,-1,SHADE);else triangle(c,x-10,y,1,SHADE);
            int a=x+(i==0?-11:7);fill(c,a,y-9,a+3,y+9,SHADE);
        }else if(i==1)triangle(c,x-7,y,1,SHADE);
        else if(i==2){fill(c,x-8,y-8,x-2,y+8,SHADE);fill(c,x+2,y-8,x+8,y+8,SHADE);}
        else if(i==3)fill(c,x-8,y-8,x+8,y+8,SHADE);
        else{
            for(int j=0;j<8;j++)fill(c,x-j-1,y-9+j*1.5f,x+j+1,y-7+j*1.5f,SHADE);
            fill(c,x-9,y+5,x+9,y+9,SHADE);
        }
    }
    @Override protected void draw(Canvas c){
        update();
        if(listStyle!=style){listStyle=style;resetList();}
        if(style>0){
            faces.frame(c,s,model,st,prof,now,music);
            if(now<filmUntil)banner(c,t(AmpFaces.FILM[film[style]]));else lookBanner(c,AmpFaces.NAMES[style],style,LOOKS,lookUntil);
            return;
        }
        shape();
        if(ex!=0||ey!=0){face=recycle(face);still(c,phone?1:0);}   // a phone's shape: kept at its px
        else{if(stale(face,800,428)||faceVol!=vol()){
            // The dashboard draws its own 52 px header. Store only the area we blit.
            face=recycle(face);face=sheet(800,428,true);
            faceVol=vol();String k=faceVol?"vol":"";
            if(!stored(face,"namp",k)){
                Canvas fixed=on(face);
                fixed.translate(0,-52);
                printFace(fixed);
                store(face,"namp",k);
            }
        }
        put(c,face,0,52,800,428);}
        player(c);
        if(eq)equalizer(c);else{well(c,15,294,473+wx,467+eh);analyzer(c,20,300,448+wx,162+eh);}
        if(playlist)list(c);else analyzer(c,pl+21,pt+51,pr-pl-49,pb-pt-(status<0?128:156));
        statusKeys(c);
        if(now<gainUntil)banner(c,t("막대 높이")+" "+Math.round((1+.8f*sensitivity)*100)+" %");else lookBanner(c,AmpFaces.NAMES[0],0,LOOKS,lookUntil);
    }
    @Override boolean lookStep(int dir){
        if(lookArmed(this,now))style=stepped(style,dir,LOOKS);
        filmUntil=0;lookUntil=now+1800;return true;
    }
    @Override boolean control(float x,float y){return true;}   // the phone hands every tap to tap(): it does the halves too
    private boolean tapFace(float x,float y){
        int k=faces.hit(x,y);
        if(k==AmpFaces.PREV||k==AmpFaces.NEXT)return lookStep(k==AmpFaces.PREV?-1:1);
        if(k==AmpFaces.PICTURE){film[style]=(film[style]+1)%AmpFaces.FILMS;filmUntil=now+1800;}
        else if(k==AmpFaces.VOLUME)return true;   // its gesture is VehicleDash's (volBox)
        else if(k>=AmpFaces.BUTTON)switch(k-AmpFaces.BUTTON){case 0:film[1]=AmpFaces.WAVE;break;case 1:film[1]=AmpFaces.BARS;break;case 2:eq=!eq;break;default:playlist=!playlist;}
        else{cmd=k;faces.press(k);}
        return true;
    }
    @Override void taps(Taps t){
        float[] b=volBox();if(b!=null)t.add("vol.bar","",volText(),b[0],b[1],b[2],b[3],Taps.TAP|Taps.SWIPE);
        if(style>0){faces.taps(t);return;}
        shape();t.add("look.prev","previous look","",2,52,244+wx/2,88,Taps.TAP);t.add("look.next","next look","",244+wx/2,52,486+wx,88,Taps.TAP);
    }
    private void player(Canvas c){
        if(playing)triangle(c,44,113,1,GREEN);
        else if(music!=null&&music.playState==0){fill(c,43,106,48,120,GREEN);fill(c,51,106,56,120,GREEN);}
        else fill(c,43,107,55,119,HI);
        if(remaining&&total>0)fill(c,62,112,70,114,GREEN);
        digits(c,time);
        if(rate==0)mono(c,scope?"WAVE":"FFT",107,158,12,0xff778886,Paint.Align.CENTER);
        else if(scope){
            float k=13*(1+.8f*sensitivity);
            for(int j=1;j<76;j++)
                line(c,40+(j-1)*1.79f,153-clamp(wave[4*j-4]*k,-17,17),40+j*1.79f,153-clamp(wave[4*j]*k,-17,17),1.7f,WHITE);
        }else analyzer(c,40,140,136,26);
        String title=titleLine.isEmpty()?t("재생 중인 곡 없음"):titleLine;
        marquee(c,title,197,113,267+wx,17,GREEN,Typeface.DEFAULT_BOLD,36);
        bold(c,source.isEmpty()?"---":source,224,142,source.length()>6?11:15,GREEN,Paint.Align.CENTER);
        mono(c,rate==0?"--":Integer.toString(rate/1000),309,142,15,GREEN,Paint.Align.CENTER);
        boolean vol=vol();int x=197+(vol?Math.round(95f*level()/VehicleVolume.MAX):(int)(95*(sensitivity+1)*.5f));
        if(vol)mono(c,volText(),424,142,15,level()<0?HI:GREEN,Paint.Align.CENTER);
        if(!vol||level()>=0){fill(c,196,162,x+5,166,0xffb64c3c);grip(c,x,155);}
        grip(c,325+(int)((fall-.5f)*18),155);
        indicator(c,391+wx,163,eq);indicator(c,436+wx,163,playlist);
        int thumb=31+(int)((386+wx)*(music==null?0:music.progress()));
        metal(c,thumb,183,thumb+46,200,false);
        fill(c,thumb+3,185,thumb+43,198,0xffae9359);
        rim(c,thumb+5,187,thumb+41,196,0xfffff1b9,0xff6a5520);
        if(now<lift&&pressed>=0)transport(c,pressed,true);
    }
    private void digits(Canvas c,String text){
        float dx=Math.min(21,103f/(text.length()-.55f));
        float x=173-(text.length()-.55f)*dx;
        for(int j=0;j<text.length();j++){
            char ch=text.charAt(j);
            if(ch==':'){fill(c,x+3,106,x+6,109,GREEN);fill(c,x+3,117,x+6,120,GREEN);x+=dx*.45f;continue;}
            int mask=ch=='-'?64:digitMask[ch-'0'];
            float r=x+dx-5;
            for(int i=0;i<7;i++){
                int color=(mask&(1<<i))==0?0xff061507:GREEN;
                if(i==0||i==3||i==6){
                    int y=i==0?100:i==3?123:112;fill(c,x+1,y,r,y+2,color);
                }else{
                    float left=i==1||i==2?r-1:x;int y=i==1||i==5?101:113;
                    fill(c,left,y,left+2,y+11,color);
                }
            }
            x+=dx;
        }
    }
    private static final int[] digitMask={63,6,91,79,102,109,125,7,127,111};
    private void grip(Canvas c,int l,int y){
        metal(c,l,y,l+16,y+18,false);
        for(int k=4;k<14;k+=4)fill(c,l+k,y+3,l+k+1,y+15,INK);
    }
    private void analyzer(Canvas c,int l,int t,int w,int h){
        if(h>60)fill(c,l,t,l+w,t+h,0xff020603);
        float step=w/32f;
        int slot=h>60?12:10;
        float dy=h/(float)slot;
        float scale=1+.8f*sensitivity;
        for(int i=0;i<32;i++){
            int height=rate==0?0:Math.min(slot,Math.round(levels[i]*scale*slot));
            float x=l+(int)(i*step),right=l+(int)((i+1)*step)-1;
            for(int j=0;j<height;j++){
                float y=t+h-j*dy;
                fill(c,x,y-dy+1,right,y,PALETTE[j*12/slot]);
            }
            if(rate!=0&&caps[i]>0){
                float y=t+h-Math.min(h,Math.max(2,caps[i]*h*scale));
                fill(c,x,y,right,y+2,LIGHT);
            }
        }
    }
    static float fraction(int id,float value){
        if(id==Telemetry.POWER)return value/350;
        if(id==Telemetry.TORQUE)return value/500;
        return Tiles.fraction(id,value);
    }
    private void equalizer(Canvas c){
        indicator(c,22,310,!peak);indicator(c,83,310,peak);
        for(int k=0;k<SIGNAL.length;k++){
            int id=SIGNAL[k],x=sliderX(k);
            float value=v(id);
            if(!Float.isNaN(value)&&(Float.isNaN(maxima[k])||value>maxima[k]))maxima[k]=value;
            if(peak)value=maxima[k];
            boolean valid=!Float.isNaN(value);
            String number=valid?fmt(id==Telemetry.BOOST?"%.2f":id==10?"%.1f":"%.0f",value):"--";
            int level=Tiles.level(id,value);
            int ink=!valid?HI:level==2?danger():level==1||peak?GOLD:GREEN;
            if(valid){
                int y=425+eh-Math.round(clamp(fraction(id,value),0,1)*(80+eh));
                metal(c,x-10,y-9,x+10,y+9,false);
                fill(c,x-7,y-3,x+7,y+3,INK);
                fill(c,x-7,y,x+7,y+1,k==gauge?GREEN:WHITE);
            }else fill(c,x-3,337,x+3,434+eh,0xff706039);
            mono(c,number,x,454+eh,(number.length()>4?12:14)+Math.min(3,wx/20),ink,Paint.Align.CENTER);
            bold(c,LABEL[k],x,472+eh,12,k==gauge?GOLD:WHITE,Paint.Align.CENTER);
            if(k==gauge){
                rim(c,x-22-wx/20,438+eh,x+22+wx/20,459+eh,GOLD,0xff947239);
                String name=t(Telemetry.name(id));
                bold(c,name,157,318,width(name,15,Typeface.DEFAULT_BOLD)>110?12:15,WHITE,Paint.Align.LEFT);
                mono(c,number,319+wx,318,18,ink,Paint.Align.RIGHT);
                bold(c,Tiles.unit(id),327+wx,318,14,GOLD,Paint.Align.LEFT);
            }
        }
    }

    // The playlist (from upstream 4b9485ce): the whole iPod play order or the USB titles, else the tracks played here; a
    // finger drags it, its bar too (scroll). VISIBLE_ROWS are drawn, however long it is. AmpFaces draws the same list its way.
    private static final int VISIBLE_ROWS=11,LIST_TOP=118,ROW_HEIGHT=22;
    private int selected=-1,rangeStart=-1,rangeTotal=-1;
    int rowCount,nowRow,first=-1;
    private float top;
    private boolean showHistory;
    private String range="";
    private AmpQueue queue;
    private void resetList(){first=selected=rangeStart=-1;}
    void setQueue(AmpQueue q){if(q!=queue){queue=q;resetList();}}
    private int maxFirst(){return Math.max(0,rowCount-visible());}
    private int visible(){return style==0?listRows():faces.list==null?VISIBLE_ROWS:(int)faces.list[4];}
    /** The list's rows and the first one shown, for this frame; true when it is the tracks played here (최근 재생). */
    boolean rows(){
        boolean historyOnly=showHistory||queue==null;
        rowCount=historyOnly?count+1:queue.titles.length;
        nowRow=historyOnly?count:queue.current;
        if(first<0)top=first=Math.max(0,nowRow-2);
        if(first>maxFirst())top=first=maxFirst();
        return historyOnly;
    }
    private String placed="";private int placedRow=-2,placedOf=-1;
    /** "3 / 11": the playing track's place, or the rows on show when it is not known. */
    String range(int end){
        int k=nowRow<0?-1-end:nowRow;
        if(placedRow!=k||placedOf!=rowCount){placedRow=k;placedOf=rowCount;placed=(nowRow<0?end:nowRow+1)+" / "+rowCount;}
        return placed;
    }
    String rowName(int i){
        if(i==nowRow)return titleLine.isEmpty()?t("재생 중인 곡 없음"):titleLine;
        if(showHistory||queue==null)return history[count-1-i];
        String s=queue.titles[i];return s==null?"—":s;
    }
    String rowLen(int i){return i==nowRow?duration:showHistory||queue==null?times[count-1-i]:"";}
    private void list(Canvas c){
        boolean historyOnly=rows();
        int rows=listRows(),end=Math.min(rowCount,first+rows),list=pt+LIST_TOP-54;
        if(rangeStart!=first||rangeTotal!=rowCount){rangeStart=first;rangeTotal=rowCount;range=(first+1)+"–"+end+" / "+rowCount;}
        String label=historyOnly?t("최근 재생"):queue.ids==null?t("USB · 제목순"):nowRow<0?t("iPod · 위치 미확인"):t("iPod · 재생 목록");
        bold(c,label,pl+23,pt+56,13,GOLD,Paint.Align.LEFT);
        mono(c,range,pr-28,pt+56,range.length()>15?11:13,STEEL,Paint.Align.RIGHT);
        fill(c,pl+18,pt+60,pr-24,pt+61,0xff333744);
        int focus=selected<0?nowRow:selected;
        int left=pl+(rowCount>=10000?75:rowCount>=1000?65:rowCount>=100?57:49);
        for(int i=first;i<end;i++){
            int y=list+(i-first)*ROW_HEIGHT;
            boolean chosen=i==focus;
            if(chosen)fill(c,pl+17,y,pr-23,y+ROW_HEIGHT,BLUE);
            int ink=i==nowRow?WHITE:GREEN;
            String name,len="";
            if(i==nowRow){name=titleLine.isEmpty()?t("재생 중인 곡 없음"):titleLine;len=duration;}
            else if(historyOnly){name=history[count-1-i];len=times[count-1-i];}
            else{name=queue.titles[i];if(name==null){name="--";ink=HI;}}   // a row the stock player did not name keeps its place
            mono(c,(i+1)+".",left-5,y+16,14,ink,Paint.Align.RIGHT);
            float w=pr-(len.isEmpty()?30:75)-left;
            if(chosen)marquee(c,name,left,y+16,w,15,ink,Typeface.DEFAULT,25);
            else{
                c.save();c.clipRect(left,y,left+w,y+ROW_HEIGHT);
                text(c,name,left,y+16,15,ink,Paint.Align.LEFT,Typeface.DEFAULT);c.restore();
            }
            if(!len.isEmpty())mono(c,len,pr-27,y+16,14,ink,Paint.Align.RIGHT);
        }
        if(queue==null&&end-first<rows)text(c,t("다음 곡 정보 없음"),pl+23,list+16+ROW_HEIGHT*(end-first),14,0xff808f87,Paint.Align.LEFT,Typeface.DEFAULT);
        int x=pr-17,y=pt+40+Math.round((float)(pb-pt-144)*first/Math.max(1,maxFirst()));
        fill(c,x,y,x+11,y+32,0xff93763d);
        rim(c,x,y,x+11,y+32,0xffffe290,0xff5b4424);
        fill(c,x+3,y+3,x+7,y+28,0xffd3b66d);
    }
    /** A finger down at (downX, downY) moved to y, dy since its last move: the list follows it, or its bar goes there. */
    boolean scroll(float downX,float downY,float y,float dy){
        shape();float[] g=style==0?AmpFaces.LIST[0]:faces.shaped(style);
        if(g==null||!playlist&&style<2||maxFirst()==0)return false;
        if(style>0?downX<g[0]||downX>g[2]||downY<g[1]||downY>g[1]+g[3]*g[4]:downX<pl+13||downY<pt+38||downY>pb-(status>=0?97:67))return false;
        top=clamp(style==0&&downX>=pr-30?maxFirst()*(y-pt-56)/(pb-pt-144):top-dy/g[3],0,maxFirst());
        first=Math.round(top);selected=-1;return true;
    }

    // The PD sends the TCS / ESC OFF lamps and the ABS warning (Telemetry 22-24), not control activity: lit = that lamp.
    private static final String[] WHEEL={"FL","FR","RL","RR"};
    private static final String[] KEYS={"ESC","TCS","ABS","BRK","TPMS"};
    static final int[] CHANNELS={Telemetry.ESC,Telemetry.TCS,Telemetry.ABS,10};
    private int status=-1;
    private boolean temperatures;
    private void statusKeys(Canvas c){
        for(int i=0;i<KEYS.length;i++){
            float x=keyX(i),r=keyX(i+1)-3,p=(pr-pl-79)/4f;
            boolean chosen=status==i;
            float value=i<4?v(CHANNELS[i]):Float.NaN;
            boolean known=!Float.isNaN(value),active=i==3&&value>Telemetry.BRAKING_BAR,warning=i<3&&value>0;
            if(i==4){
                for(int j=0;j<4;j++){
                    float psi=v(Telemetry.TPMS_FL+j);
                    known|=!Float.isNaN(psi);
                    warning|=Tiles.level(Telemetry.TPMS_FL+j,psi)>0;
                }
            }
            metal(c,(int)x,pb-53,(int)r,pb-14,chosen);
            int ink=warning?0xffff6331:active?0xffffc01c:known?0xff174534:0xff414651;
            fill(c,x+8,pb-47,r-8,pb-39,EDGE);
            fill(c,x+10,pb-45,r-10,pb-41,ink);
            bold(c,KEYS[i],(int)((x+r)/2),pb-22,13,chosen?WHITE:INK,Paint.Align.CENTER);
            if(!chosen)continue;
            fill(c,pl+17,pb-96,pr-23,pb-67,0xff0a1014);
            fill(c,pl+17,pb-96,pr-23,pb-95,RIM);
            if(i==4){
                bold(c,temperatures?"°C":Tiles.unit(Telemetry.TPMS_FL),pl+25,pb-75,15,GOLD,Paint.Align.LEFT);
                for(int j=0;j<4;j++){
                    int id=(temperatures?Telemetry.TIRE_TEMP_FL:Telemetry.TPMS_FL)+j;
                    float n=v(id);
                    bold(c,WHEEL[j],pl+59+j*p,pb-76,11,STEEL,Paint.Align.LEFT);
                    mono(c,Float.isNaN(n)?"--":fmt("%.0f",n),pl+96+j*p,pb-74,16,
                            Tiles.level(id,n)>0?GOLD:GREEN,Paint.Align.CENTER);
                }
            }else{
                bold(c,t(Telemetry.LABELS[CHANNELS[i]]),pl+26,pb-75,15,WHITE,Paint.Align.LEFT);
                String detail=!known?t("신호 없음"):i==3?fmt("%.1f",value)+" bar":Telemetry.label(CHANNELS[i],value);
                bold(c,detail,pr-33,pb-75,15,warning||active?GOLD:WHITE,Paint.Align.RIGHT);
            }
        }
    }
    /** The sensitivity (the volume's on the car: volBox) and fall sliders: a tap puts the grip there. */
    private boolean slider(float x,float y){
        if(y<151||y>177)return false;
        if(x>=187&&x<=315){if(vol())return true;sensitivity=clamp((x-252)/48,-1,1);scope=false;return true;}
        if(x>=317&&x<=378){fall=.5f+1.5f*clamp((x-333)/27,0,1);scope=false;return true;}
        return false;
    }
    @Override boolean tap(float x,float y){
        if(style>0)return tapFace(x,y);
        shape();boolean up=ey>0;
        if((up||x<pl)&&y<88)return lookStep(x<244+wx/2?-1:1);   // the player's title bar
        if(up?y>=pt:x>=pl){
            if(y>=pb-61){
                int key=(int)clamp((x-keyX(0)+1)/(keyX(1)-keyX(0)),0,4);
                if(key==4&&status==4&&!temperatures)temperatures=true;
                else{status=key==status?-1:key;temperatures=false;}
            }else if(y>=pb-97&&status>=0)status=-1;
            else if(!playlist)playlist=true;
            else if(y<pt+36){if(queue!=null){showHistory=!showHistory;resetList();}}   // its title: 최근 재생 / the whole list
            else if(y<pt+LIST_TOP-54)resetList();   // back to the track playing
            else if(y<pt+LIST_TOP-54+ROW_HEIGHT*listRows()){
                int row=first+(int)(y-pt-LIST_TOP+54)/ROW_HEIGHT;
                selected=row>=rowCount||row==selected?-1:row;
            }
            return true;
        }
        if(x<8)return false;
        if(slider(x,y))return true;
        if(y>=88&&y<=176&&x<185){if(y<134)remaining=!remaining;else scope=!scope;return true;}
        if(y>=148&&y<=178&&x>=379+wx){
            if(x<429+wx)eq=!eq;else playlist=!playlist;
            return true;
        }
        if(y>=205&&y<253&&x>=22&&x<=283&&(!phone||x>=235)){
            int k=x>=235?5:Math.min(4,(int)((x-29)/40));
            pressed=k;lift=now+180;
            if(k==5)playlist=!playlist;
            else if(k==0||k==4)cmd=k==0?-1:1;
            else if(k==2||k==1&&!playing||k==3&&playing)cmd=0;
            return true;
        }
        if(y<291)return false;
        if(!eq){eq=true;return true;}
        if(y>=330){gauge=(int)clamp((x-14)/(46+wx/10),0,SIGNAL.length-1);return true;}
        if(x<144){peak=x>=75;return true;}
        if(x>=381+wx){resetPeaks();peak=false;return true;}
        return false;
    }
}
