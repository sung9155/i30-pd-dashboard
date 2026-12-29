package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;

/** N앰프's five added looks (owner 12-23): 1 세 칸 앰프, 2 와이드 데크, 3 둥근 라디오, 4 영상 재생기, 5 시네마; 0 is the face
 *  NAmpCluster draws itself. Each has a picture: AmpScenes' eight (AmpFilm), the waveform or the 32 bars. NAmpCluster keeps
 *  the track, the spectrum and the list; this only draws them and says what a tap hit. No reading: "—"; no signal: the
 *  waveform a flat line, the bars unlit. */
final class AmpFaces extends ClusterKit {
    static final int WAVE=AmpScenes.COUNT,BARS=WAVE+1,FILMS=BARS+1;
    static final String[] NAMES={"기본","세 칸 앰프","와이드 데크","둥근 라디오","영상 재생기","시네마"};
    static final String[] FILM={"네온 미로","플라스마","빛줄기 회로","네온 터널","밤 고속도로","노을 해안도로","산길 와인딩","튕기는 테이프","파형","막대"};
    /** By look: the picture it starts with, the picture's box {l, t, w, h, corner}, the keys {cx, cy, size, gap} and the
     *  playlist {l, t, r, row height, rows}. */
    static final int[] FIRST={0,WAVE,BARS,1,4,5};
    static final int[][] STAGE={null,{22,74,226,92,5},{14,64,772,206,8},{28,78,376,196,24},{0,52,800,328,0},{0,52,800,428,0}};
    private static final float[][] KEY={null,{100,230,18,60},{470,312,24,72},{216,422,26,92},{400,432,26,84},{400,430,26,88}};
    static final float[][] LIST={{500,118,776,22,11},{502,96,782,29,11},null,{446,104,774,31,8},null,null};
    /** The car's volume ({l, t, r, b}; NAmpCluster.vol): slid left / right, − / + a tap. The keys of 와이드 데크 and 둥근 라디오 make
     *  room for it, 세 칸 앰프's four buttons get narrower; without it the faces are as before. */
    private static final float[][] VOL={null,{196,214,302,246},{496,296,612,328},{160,371,272,398},{150,449,268,477},{540,412,656,440}};
    private static final float[] KEY2={392,312,22,64},KEY3={216,436,22,92};
    private float[] keys(int s){return a.vol()?s==2?KEY2:s==3?KEY3:KEY[s]:KEY[s];}
    private float switchL(){return a.vol()?308:205+wx;}
    private float switchW(){return a.vol()?41:66;}
    private final float[] vb=new float[4];
    float[] volBox(int s){float[] b=VOL[s];vb[0]=b[0]-4;vb[1]=b[1]-6;vb[2]=b[2]+4;vb[3]=Math.min(480,b[3]+6);return vb;}
    private void volStill(Canvas c){
        if(!a.vol())return;float[] b=VOL[style];boolean over=style==5;
        round(c,b[0],b[1],b[2],b[3],6,over?0x96000000:style==3?bg:trk);float y=(b[1]+b[3])/2+6;
        bold(c,"−",b[0]+13,y,18,over?0xffffffff:txt,C);bold(c,"+",b[2]-13,y,18,over?0xffffffff:txt,C);
    }
    private void volLive(Canvas c){
        if(!a.vol())return;float[] b=VOL[style];int v=a.level();
        fitText(c,a.volText(),(b[0]+b[2])/2,(b[1]+b[3])/2+4,15,b[2]-b[0]-46,v<0?mut:style==5?0xffffffff:txt,C,Typeface.DEFAULT_BOLD);
        if(v>0)fill(c,b[0]+8,b[3]-4,b[0]+8+(b[2]-b[0]-16)*v/VehicleVolume.MAX,b[3]-2,acc);
    }
    private static final int[] DIAL={0,4,7},FEW={1,0,4};
    private static final String[] LABEL={"RPM","km/h","가속","브레이크","부스트","출력","토크","유온","수온","흡기"};
    private static final String[] LAMP={"ESC","TCS","ABS","BRK","TPMS"},SWITCH={"파형","막대","차량","목록"};
    private static final Paint.Align L=Paint.Align.LEFT,C=Paint.Align.CENTER,R=Paint.Align.RIGHT;
    private static final int WARN=0xffff6331,GOLD=0xffffc01c;
    private final NAmpCluster a;
    final AmpFilm film=new AmpFilm();
    private final Paint pic=new Paint(0);
    private final android.graphics.Rect from=new android.graphics.Rect();
    private final float[] lines=new float[4*(AmpSpectrum.SAMPLES-1)];
    private final Shader dusk=new LinearGradient(0,52,0,150,0x96000000,0,Shader.TileMode.CLAMP),
            floor=new LinearGradient(0,350,0,480,0,0xcd000000,Shader.TileMode.CLAMP);
    private int style,acc,txt,mut,pan,lin,trk,dim,bg;
    /** A key just pressed (-1, 0, 1), lit until then. */
    private int down;private long downUntil;
    AmpFaces(NAmpCluster amp){a=amp;}
    @Override void trim(){super.trim();film.release();}
    /** The two full pictures' sides: the car's screen, on a phone lying down its whole area (PixelCluster.extL, as 쇼); in: clear of
     *  a notch; dn: how far under the car's screen the area goes (a tablet), the readouts at its foot. */
    private float wl,wr,inL,inR,dn;
    /** A phone's shape (ClusterKit.ex, ey; Shapes). Lying down the panels are wider (wx: the left ones); upright (up) they stand under each
     *  other, narrower than the car's screen, so larger. stage, list: STAGE's and LIST's boxes there; the list's panel is (pl, pt) -
     *  (pr, pb), eh how much taller 세 칸 앰프's sliders are, rs 와이드 데크's row of values, or video's. */
    private boolean up,col3;private float wx,eh,pl,pt,pr,pb,rs;private final float[] stage=new float[5];float[] list;private final float[] listBox=new float[5];
    float[] shaped(int k){
        up=ey>0;wx=up?0:Math.max(0,ex/2);eh=up?ey*.4f:0;col3=false;for(int i=0;i<5;i++)stage[i]=STAGE[k][i];list=LIST[k];
        float wide=Math.max(0,ex);
        if(k==1){if(up){pl=10;pt=478+eh;pr=486;}else{pl=494+wx;pt=62;pr=790+wide;stage[2]+=wx;}pb=470+ey;box(pl+8,pt+34,pr-8,408);}
        else if(k==2){if(up){rs=(300+ey)*.11f;stage[2]=772+ex;stage[3]=(300+ey)*.45f;}else stage[2]+=wide;}
        else if(k==3){col3=!up&&ex>=130;stage[3]+=low();pl=up?12:col3?572:432;pt=up?ringY(0)+36*ringK()+10:62;pr=up?420:788+wide;pb=up||col3?470+ey:362;box(pl+14,pt+42,pr-14,300);}
        else if(k==4)rs=up?Math.max(96,ey*.26f):0;
        return list;
    }
    private void box(float l,float t,float r,float h){float[] g=LIST[style];list=listBox;list[0]=l;list[1]=t;list[2]=r;list[3]=g[3];list[4]=g[4]+(float)Math.floor((pb-pt-h)/g[3]);}

    @Override protected void draw(Canvas c){
        shaped(style=NAmpCluster.style);
        themeLook();acc=thAcc;boolean n="n".equals(Theme.current().id);
        txt=0xfff2f6f8;mut=0xff91a5ae;pan=n?0xff10161b:0xff101820;lin=n?0xff283238:0xff293943;trk=n?0xff1d262c:0xff1b2228;dim=n?0xff16262f:0xff12212a;bg=n?0xff07090b:0xff070a0c;
        int f=shown(style);
        wl=-PixelCluster.extL*4;wr=800+ex+PixelCluster.extR*4;inL=wl+PixelCluster.inL*4;inR=wr-PixelCluster.inR*4;dn=PixelCluster.extB*4+ey-(style==4?rs:0);
        if(style==4&&(wr-wl>800||dn>0))stillPart(c);else if(style!=5)still(c,key(key(key(2,style),style==1?f:0),(a.eq?1:0)|(a.playlist?2:0)|(phone?4:0)|(a.vol()?8:0)));
        picture(c,f);
        switch(style){case 1:amp(c);break;case 2:deck(c);break;case 3:radio(c);break;case 4:video(c);break;default:cinema(c);}
        transport(c);if(style==5)volStill(c);volLive(c);
    }

    // ---- what stands still -------------------------------------------------------------------------------------------
    @Override protected void stillPart(Canvas c){
        fill(c,wl,52,wr,480+PixelCluster.extB*4+ey,bg);
        if(style==1){
            round(c,10,62,486+wx,262,8,pan);round(c,10,270,486+wx,470+eh,8,pan);round(c,pl,pt,pr,pb,8,pan);
            round(c,24,186,472+wx,192,3,trk);
            for(int i=phoneShape()?2:0;i<4;i++){float x=switchL()+3+i*switchW(),w=switchW()-6;boolean on=switched(i);round(c,x,214,x+w,246,6,on?dim:trk);fitText(c,t(SWITCH[i]),x+w/2,236,15,w-(a.vol()?2:6),on?acc:mut,C,Typeface.DEFAULT_BOLD);}
            if(a.eq)for(int i=0;i<10;i++){float x=slideX(i);round(c,x-4,306,x+4,440+eh,4,trk);fitText(c,t(LABEL[i]),x,460+eh,LABEL[i].length()>3?11:13,44,mut,C,Typeface.DEFAULT);}
            for(int i=0;i<5;i++){float x=lampX(i),r=lampX(i+1)-4.5f;round(c,x,pb-40,r,pb-12,5,pan);outline(c,x,pb-40,r,pb-12,5,1,lin);}
        }else if(style==2){
            if(phoneShape()){deckStill(c);return;}
            round(c,16,350,784,356,3,trk);
            for(int i=0;i<10;i++){float x=14+i*77.4f;round(c,x,374,x+73,468,7,pan);fitText(c,t(LABEL[i]),x+36.5f,396,14,68,mut,C,Typeface.DEFAULT);
                if(i>1)text(c,Tiles.unit(NAmpCluster.SIGNAL[i]),x+36.5f,446,12,mut,C,Typeface.DEFAULT);round(c,x+8,455,x+65,459,2,trk);}
        }else if(style==3){
            round(c,12,62,420,470,34,pan);round(c,pl,pt,pr,pb,34,pan);round(c,48,356+low(),384,363+low(),3.5f,trk);
            for(int i=0;i<3;i++){float k=ringK();ring3(c,i,270,trk);fitText(c,t(LABEL[DIAL[i]]),ringX(i),ringY(i)+24*k,12*k,60*k,mut,C,Typeface.DEFAULT);}
        }else if(style==4){
            fill(c,wl,380+dn,wr,385+dn,trk);
            for(int i=0;i<3;i++)if(up)text(c,t(LABEL[FEW[i]]),(wr-wl)*(2*i+1)/6,480+ey-16,17,mut,C,Typeface.DEFAULT);else text(c,t(LABEL[FEW[i]]),inR-18-(2-i)*92,456+dn,14,mut,R,Typeface.DEFAULT);
        }
        volStill(c);
    }
    private float slideX(int i){return 40+wx/20+i*(46.4f+wx/10);}
    private float lampX(int i){return pl+10+i*(pr-pl-13.5f)/5;}
    private static boolean phoneShape(){return ex!=0||ey!=0;}
    /** 둥근 라디오's three gauges: a row under the list, upright between the two panels, on a wide phone a column of larger ones. */
    private float ringK(){return col3?1.27f:up?clamp(1.14f+(ey-286)*.001f,1,1.36f):1;}
    private float ringX(int i){return col3?496:up?72+144*i:432+Math.max(0,ex)/6+59+i*(119+Math.max(0,ex)/3);}
    private float ringY(int i){return col3?130+136*i:up?488+44*ringK():418;}
    /** A phone's 둥근 라디오 has no keys under its bar: the picture is as much taller. */
    private static float low(){return phoneShape()?60:0;}
    // 와이드 데크 on a phone: lying down its row of ten wider, upright five rows of two, the numbers larger
    private float cellW(){return up?(772+ex-8)/2:73+ex/10;}
    private float cellX(int i){return up?14+(i%2)*(cellW()+8):14+i*(77.4f+ex/10);}
    private float cellY(int i){return stage[1]+stage[3]+104+(up?i/2*rs:0);}
    private float cellH(){return up?rs-7:94;}
    private void deckStill(Canvas c){
        float y=stage[1]+stage[3]+80;round(c,16,y,784+ex,y+6,3,trk);
        for(int i=0;i<10;i++){float x=cellX(i),t=cellY(i),w=cellW(),h=cellH();round(c,x,t,x+w,t+h,7,pan);round(c,x+8,t+h-13,x+w-8,t+h-9,2,trk);
            if(up)fitText(c,t(LABEL[i]),x+11,t+25,17,w*.45f,mut,L,Typeface.DEFAULT);else fitText(c,t(LABEL[i]),x+w/2,t+23,16,w-6,mut,C,Typeface.DEFAULT);
            if(i>1&&!up)text(c,Tiles.unit(NAmpCluster.SIGNAL[i]),x+w/2,t+72,13,mut,C,Typeface.DEFAULT);}
    }
    /** The picture look k shows. A phone gets no waveform or spectrum from the car (a flat line, bars never lit): a scene in their place. */
    static int shown(int k){int f=NAmpCluster.film[k];return phoneShape()&&f>=WAVE?f==WAVE?2:3:f;}
    private boolean switched(int i){int f=NAmpCluster.film[1];return i==0?f==WAVE:i==1?f==BARS:i==2?a.eq:a.playlist;}
    private void ring3(Canvas c,int i,float sweep,int color){
        float k=ringK(),x=ringX(i),y=ringY(i);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7*k);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(col(color));
        r.set(x-44*k,y-44*k,x+44*k,y+44*k);c.drawArc(r,135,sweep,false,p);p.setStrokeCap(Paint.Cap.BUTT);p.setStyle(Paint.Style.FILL);
    }

    // ---- the picture ---------------------------------------------------------------------------------------------------
    private void picture(Canvas c,int f){
        float[] s=stage;int l=(int)s[0],top=(int)s[1],w=(int)s[2],h=(int)s[3];
        if(w==800){l=(int)wl;w=(int)(wr-wl);h+=(int)dn;}
        if(f<WAVE){
            int vw=Math.min(AmpScenes.W,Math.round(AmpScenes.H*w/(float)h)),vh=Math.min(AmpScenes.H,Math.round(AmpScenes.W*h/(float)w));   // the picture covers its box: the middle of it
            float low=0;if(a.rate!=0)for(int i=0;i<5;i++)low+=a.levels[i]/5;
            android.graphics.Bitmap b=film.next(f,now,v(7),v(0),low,vw,vh);
            int x=(AmpScenes.W-vw)/2,y=(AmpScenes.H-vh)/2;from.set(x,y,x+vw,y+vh);r.set(l,top,l+w,top+h);c.drawBitmap(b,from,r,pic);
        }else{
            fill(c,l,top,l+w,top+h,0xff05080a);
            if(f==WAVE)wave(c,l,top,w,h);else bars(c,l,top,w,h);
        }
        if(s[4]>0){int ink=style==2?bg:pan;corner(c,l,top,0,s[4],ink);corner(c,l+w,top,90,s[4],ink);corner(c,l+w,top+h,180,s[4],ink);corner(c,l,top+h,270,s[4],ink);}
    }
    /** 4.2 cannot clip to a round shape: the box's corner, painted over the picture. */
    private void corner(Canvas c,float x,float y,float turn,float rad,int ink){
        path.reset();path.moveTo(0,0);path.lineTo(rad,0);r.set(0,0,2*rad,2*rad);path.arcTo(r,270,-90);path.close();
        c.save();c.translate(x,y);c.rotate(turn);poly(c,ink);c.restore();
    }
    private void wave(Canvas c,float l,float top,float w,float h){
        float mid=top+h/2;
        if(a.rate==0){line(c,l,mid,l+w,mid,1.5f,trk);return;}
        float dx=w/(AmpSpectrum.SAMPLES-1),k=h*.45f;
        for(int i=0,j=0;i<AmpSpectrum.SAMPLES-1;i++){lines[j++]=l+i*dx;lines[j++]=mid-a.wave[i]*k;lines[j++]=l+(i+1)*dx;lines[j++]=mid-a.wave[i+1]*k;}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h>150?2.5f:1.7f);p.setColor(0xffe5ecf5);c.drawLines(lines,0,lines.length,p);p.setStyle(Paint.Style.FILL);
    }
    /** 32 bands of 16 blocks: unlit columns, the lit part in three colours, then the gaps between the blocks over them. */
    private void bars(Canvas c,float l,float top,float w,float h){
        float m=w/72,step=(w-2*m)/32,y1=top+h-h/16,dy=(h-h/8)/16,bw=step*.86f;
        for(int i=0;i<32;i++){
            float x=l+m+i*step;fill(c,x,y1-16*dy,x+bw,y1,0xff101a20);
            int lit=a.rate==0?0:Math.min(16,Math.round(a.levels[i]*16)),cap=a.rate==0?0:Math.min(16,Math.round(a.caps[i]*16));
            if(lit>0)fill(c,x,y1-Math.min(11,lit)*dy,x+bw,y1,0xff9fd6ee);
            if(lit>11)fill(c,x,y1-Math.min(14,lit)*dy,x+bw,y1-11*dy,0xffffba59);
            if(lit>14)fill(c,x,y1-lit*dy,x+bw,y1-14*dy,0xffff5343);
            if(cap>lit)fill(c,x,y1-cap*dy,x+bw,y1-(cap-1)*dy,cap>14?0xffff5343:cap>11?0xffffba59:0xff5d8294);
        }
        float gap=Math.max(1,dy*.22f);
        for(int i=1;i<=16;i++)fill(c,l+m,y1-i*dy,l+w-m,y1-i*dy+gap,0xff05080a);
    }

    // ---- what moves ------------------------------------------------------------------------------------------------------
    private String title(){return a.last.isEmpty()?t("재생 중인 곡 없음"):a.last;}
    private String timeAt,durAt,pair="",slash="";
    private String pair(){if(timeAt!=a.time||durAt!=a.duration){timeAt=a.time;durAt=a.duration;pair=timeAt+" / "+durAt;slash="/ "+durAt;}return pair;}
    private float value(int i){float x=v(NAmpCluster.SIGNAL[i]);return i==0?RpmText.step(x):x;}
    private String number(int i){return fmt(NAmpCluster.SIGNAL[i]==Telemetry.BOOST?"%.2f":"%.0f",value(i));}
    private float frac(int i){int id=NAmpCluster.SIGNAL[i];float x=NAmpCluster.fraction(id,Glide.bar(id,v(id)));return Float.isNaN(x)?0:clamp(x,0,1);}
    private int ink(int i,int own){int k=Tiles.level(NAmpCluster.SIGNAL[i],v(NAmpCluster.SIGNAL[i]));return k==2?danger():k==1?GOLD:own;}
    /** One line, centred at x or from it; too long for w it flows. */
    private void line1(Canvas c,String s,float x,float y,float w,float size,int color,boolean mid,Typeface face){
        float tw=width(s,size,face);if(tw<=w)text(c,s,x,y,size,color,mid?C:L,face);else marquee(c,s,mid?x-w/2:x,y,w,size,color,face,30);}
    private void bar(Canvas c,float l,float y,float rr,float h,boolean knob){
        if(music==null||!music.hasProgress())return;
        float x=l+(rr-l)*music.progress();if(l>0)dot(c,l+h/2,y+h/2,h/2,acc);fill(c,l>0?l+h/2:l,y,Math.max(x,l+h/2),y+h,acc);if(knob)dot(c,x,y+h/2,h*1.3f,txt);
    }
    private int keyN(){return phone?0:MediaState.keys(music);}   // the phone cannot press the car's player here: no keys
    private void transport(Canvas c){
        int n=keyN();float[] k=keys(style);float s=k[2],cy=k[1];boolean white=style==5;
        for(int i=-1;i<=1;i++){
            if(n==0||n==2&&i==0)continue;
            float x=k[0]+i*k[3];boolean lit=i==down&&now<downUntil;
            if(i==0&&!white)dot(c,x,cy,s*1.55f,acc);
            if(lit)dot(c,x,cy,s*1.55f,0x40ffffff);
            int ink=i==0&&!white?(Theme.modeAccent()==0?Theme.current().onAccent|0xff000000:lum(acc)>120?0xff06090c:0xffffffff):white?0xffffffff:txt;
            if(i==0&&a.playing){fill(c,x-s*.5f,cy-s*.62f,x-s*.12f,cy+s*.62f,ink);fill(c,x+s*.12f,cy-s*.62f,x+s*.5f,cy+s*.62f,ink);continue;}
            int d=i==0?1:i;float o=i==0?s*.12f:0;
            path.reset();path.moveTo(x+o-d*s*.5f,cy-s*.6f);path.lineTo(x+o+d*s*.35f,cy);path.lineTo(x+o-d*s*.5f,cy+s*.6f);path.close();poly(c,ink);
            if(i!=0)fill(c,Math.min(x+i*s*.42f,x+i*s*.62f),cy-s*.6f,Math.max(x+i*s*.42f,x+i*s*.62f),cy+s*.6f,ink);
        }
    }
    private void amp(Canvas c){
        pair();
        float tl=262+wx,ns=phoneShape()?19:15;
        seg7(c,a.time,tl,76,40,acc,trk,true);text(c,slash,tl+212,114,17,mut,R,Typeface.DEFAULT);
        line1(c,title(),tl,144,212,20,txt,false,Typeface.DEFAULT_BOLD);line1(c,a.lastArtist,tl,164,212,15,mut,false,Typeface.DEFAULT);
        bar(c,24,186,472+wx,6,true);
        if(a.eq)for(int i=0;i<10;i++){float x=slideX(i);fitText(c,number(i),x,296,ns,45,ink(i,txt),C,Typeface.DEFAULT_BOLD);
            if(Float.isNaN(v(NAmpCluster.SIGNAL[i])))continue;
            float y=440+eh-(134+eh)*frac(i);if(y<436+eh){dot(c,x,436+eh,4,acc);fill(c,x-4,y,x+4,436+eh,acc);}round(c,x-13,y-4,x+13,y+4,3,txt);}
        else{fill(c,20,280,476+wx,460+eh,0xff05080a);bars(c,20,280,456+wx,180+eh);}
        if(a.playlist)list(c);else{fill(c,pl+8,pt+8,pr-8,pb-52,0xff05080a);bars(c,pl+8,pt+8,pr-pl-16,pb-pt-60);}
        for(int i=0;i<5;i++)lamp(c,i,lampX(i),lampX(i+1)-4.5f);
    }
    /** ESC / TCS / ABS: the PD's OFF and warning lamps; BRK: braking; TPMS: a low tyre. Dim while the signal is missing. */
    private void lamp(Canvas c,int i,float l,float r){
        boolean known=false,warn=false,on=false;
        if(i==4)for(int j=0;j<4;j++){float psi=v(Telemetry.TPMS_FL+j);known|=!Float.isNaN(psi);warn|=Tiles.level(Telemetry.TPMS_FL+j,psi)>0;}
        else{float k=v(NAmpCluster.CHANNELS[i]);known=!Float.isNaN(k);on=i==3&&k>Telemetry.BRAKING_BAR;warn=i<3&&k>0;}
        if(warn||on)outline(c,l,pb-40,r,pb-12,5,1.5f,warn?WARN:GOLD);
        bold(c,LAMP[i],(l+r)/2,pb-21,13,warn?WARN:on?GOLD:known?mut:lin,C);
    }
    private void deck(Canvas c){
        if(phoneShape()){
            float y=stage[1]+stage[3],e=784+ex,tw=up?e-16-180:340+ex/2;
            line1(c,title(),16,y+36,tw,26,txt,false,Typeface.DEFAULT_BOLD);line1(c,byline(),16,y+60,tw,16,mut,false,Typeface.DEFAULT);
            seg7(c,a.time,e-158,y+20,34,acc,trk,true);text(c,a.duration,e,y+52,17,mut,R,Typeface.DEFAULT);
            bar(c,16,y+80,e,6,true);
            for(int i=0;i<10;i++){float x=cellX(i),t=cellY(i),w=cellW(),h=cellH(),f=frac(i);String u=i>1?Tiles.unit(NAmpCluster.SIGNAL[i]):"";
                if(up){float n=Math.min(48,h*.56f),uw=u.isEmpty()?0:width(u,16,Typeface.DEFAULT)+5;fitText(c,number(i),x+w-11-uw,t+h-23,n,w*.62f,ink(i,txt),R,Typeface.DEFAULT_BOLD);if(uw>0)text(c,u,x+w-11,t+h-23,16,mut,R,Typeface.DEFAULT);}
                else fitText(c,number(i),x+w/2,t+55,Math.min(32,24+ex/18),w-6,ink(i,txt),C,Typeface.DEFAULT_BOLD);
                if(f>0)fill(c,x+8,t+h-13,x+8+(w-16)*f,t+h-9,acc);}
            return;}
        float tw=a.vol()?266:340;line1(c,title(),16,306,tw,26,txt,false,Typeface.DEFAULT_BOLD);
        line1(c,byline(),16,330,tw,16,mut,false,Typeface.DEFAULT);
        seg7(c,a.time,626,290,34,acc,trk,true);text(c,a.duration,784,322,17,mut,R,Typeface.DEFAULT);
        bar(c,16,350,784,6,true);
        for(int i=0;i<10;i++){float x=14+i*77.4f,f=frac(i);fitText(c,number(i),x+36.5f,428,24,69,ink(i,txt),C,Typeface.DEFAULT_BOLD);if(f>0)fill(c,x+8,455,x+8+57*f,459,acc);}
    }
    private String artistAt,albumAt,by="";
    private String byline(){String al=music==null?"":music.album;if(artistAt!=a.lastArtist||!al.equals(albumAt)){artistAt=a.lastArtist;albumAt=al;by=al.isEmpty()||artistAt.isEmpty()?artistAt+al:artistAt+" · "+al;}return by;}
    private void radio(Canvas c){
        float o=low();
        line1(c,title(),216,312+o,368,25,txt,true,Typeface.DEFAULT_BOLD);line1(c,a.lastArtist,216,335+o,368,16,mut,true,Typeface.DEFAULT);
        bar(c,48,356+o,384,7,true);text(c,a.time,48,384+o,15,acc,L,Typeface.DEFAULT_BOLD);text(c,a.duration,384,384+o,15,mut,R,Typeface.DEFAULT);
        list(c);
        for(int i=0;i<3;i++){int k=DIAL[i];float z=ringK(),f=KeyPath.arc(270*frac(k));if(f>0)ring3(c,i,f,acc);bold(c,number(k),ringX(i),ringY(i)+6*z,22*z,ink(k,txt),C);}
    }
    private void video(Canvas c){
        float x=inL+18,w=up?inR-x-18:phone?inR-x-310:250;   // the phone has no keys in the middle
        c.save();c.translate(0,dn);
        bar(c,wl,380,wr,5,true);
        line1(c,title(),x,418,w,22,txt,false,Typeface.DEFAULT_BOLD);line1(c,a.lastArtist,x,442,w,15,mut,false,Typeface.DEFAULT);
        text(c,pair(),x,466,15,acc,L,Typeface.DEFAULT_BOLD);
        if(!up)for(int i=0;i<3;i++)bold(c,number(FEW[i]),inR-18-(2-i)*92,432,26,ink(FEW[i],txt),R);
        c.restore();
        if(up)for(int i=0;i<3;i++)bold(c,number(FEW[i]),(wr-wl)*(2*i+1)/6,480+ey-42,Math.min(60,rs*.5f),ink(FEW[i],txt),C);
    }
    private void cinema(Canvas c){
        p.setShader(dusk);fill(c,wl,52,wr,150,0xffffffff);p.setShader(null);
        float x=inL+24,e=inR-24;
        line1(c,title(),x,96,e-x,30,0xffffffff,false,Typeface.DEFAULT_BOLD);line1(c,a.lastArtist,x,122,e-x,18,0xffd0d6da,false,Typeface.DEFAULT);
        c.save();c.translate(0,dn);p.setShader(floor);fill(c,wl,350,wr,480,0xffffffff);p.setShader(null);
        if(up){   // the two numbers larger, the times under them
            p.setShader(floor);fill(c,wl,350,wr,480,0xffffffff);p.setShader(null);
            String s=number(1);bold(c,s,x,436,104,0xffffffff,L);text(c,"km/h",x+width(s,104,Typeface.DEFAULT_BOLD)+8,436,22,0xffd0d6da,L,Typeface.DEFAULT);
            bold(c,number(0),e,436,54,0xffffffff,R);text(c,"RPM",e,384,17,0xffd0d6da,R,Typeface.DEFAULT);
            text(c,a.time,x,465,17,0xffffffff,L,Typeface.DEFAULT_BOLD);text(c,a.duration,e,465,17,0xffd0d6da,R,Typeface.DEFAULT);
            fill(c,wl,475,wr,480,0x55ffffff);bar(c,wl,475,wr,5,false);c.restore();return;}
        String s=number(1);bold(c,s,x,452,58,0xffffffff,L);text(c,"km/h",x+width(s,58,Typeface.DEFAULT_BOLD)+7,452,18,0xffd0d6da,L,Typeface.DEFAULT);
        bold(c,number(0),e,452,40,0xffffffff,R);text(c,"RPM",e,412,14,0xffd0d6da,R,Typeface.DEFAULT);
        text(c,a.time,x+172,462,15,0xffffffff,L,Typeface.DEFAULT_BOLD);text(c,a.duration,e-172,462,15,0xffd0d6da,R,Typeface.DEFAULT);
        fill(c,wl,475,wr,480,0x55ffffff);bar(c,wl,475,wr,5,false);
        c.restore();
    }
    private void list(Canvas c){
        float[] g=list;boolean own=a.rows();int n=a.rowCount,end=Math.min(n,a.first+(int)g[4]);float l=g[0],rr=g[2],row=g[3];
        float size=style==1?15:17,hy=pt+(style==1?24:30),in=style==1?14:24;
        bold(c,t(own?"최근 재생":"재생 목록"),pl+in,hy,style==1?15:16,acc,L);
        text(c,a.range(end),pr-in,hy,14,mut,R,Typeface.DEFAULT);
        for(int i=a.first;i<end;i++){
            float y=g[1]+(i-a.first)*row,base=y+row/2+size*.36f-1.5f;boolean on=i==a.nowRow;
            if(on){round(c,l,y,rr,y+row-3,style==1?4:(row-3)/2,dim);round(c,l+8,y+row/2-8,l+11,y+row/2+5,1.5f,acc);}
            String s=on&&!own?title():a.rowName(i),len=a.rowLen(i);float w=rr-(len.isEmpty()?12:62)-l-20;
            if(on)line1(c,s,l+20,base,w,size,txt,false,Typeface.DEFAULT_BOLD);
            else{c.save();c.clipRect(l+20,y,l+20+w,y+row);text(c,s,l+20,base,size,mut,L,Typeface.DEFAULT);c.restore();}
            if(!len.isEmpty())text(c,len,rr-12,base,size-2,on?acc:mut,R,Typeface.DEFAULT);
        }
        if(own&&end-a.first<g[4])text(c,t("다음 곡 정보 없음"),l+20,g[1]+(end-a.first)*row+row/2+size*.36f-1.5f,14,mut,L,Typeface.DEFAULT);
    }

    // ---- taps: the keys first, then 세 칸 앰프's four buttons, the picture, and what is left steps the look by its half ------
    static final int KEYS=0,BUTTON=10,PICTURE=20,PREV=21,NEXT=22,VOLUME=30;
    /** What is at x, y: KEYS + (-1, 0, 1), BUTTON + i, VOLUME, PICTURE, or a half (PREV, NEXT). On a wide picture only its middle is
     *  the picture's, so the looks can be stepped at both sides of every face. */
    int hit(float x,float y){
        int s=NAmpCluster.style;float[] k=keys(s);int n=keyN();shaped(s);
        if(a.vol()){float[] b=volBox(s);if(x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3])return VOLUME;}
        if(n>0&&Math.abs(y-k[1])<=30&&Math.abs(x-k[0])<1.5f*k[3]){int i=Math.round((x-k[0])/k[3]);if(n==3||i!=0)return KEYS+i;}
        if(s==1&&y>=208&&y<=252&&x>=switchL()+(phoneShape()?132:0)&&x<=469+wx+(a.vol()?3:0))return BUTTON+(int)clamp((x-switchL())/switchW(),0,3);
        float[] g=stage;float w=g[2]==800?800+ex:g[2],side=w>440?130*w/800:0;if(!phoneShape()&&side>0)side=130;
        if(x>=g[0]+side&&x<=g[0]+w-side&&y>=g[1]&&y<=Math.min(g[1]+g[3],390)+(up?ey-rs*(s==4?1:0):0))return PICTURE;
        return x<400+ex/2?PREV:NEXT;
    }
    void press(int k){down=k;downUntil=now+180;}
    @Override void taps(Taps t){
        int s=NAmpCluster.style;float[] k=keys(s);int n=keyN();shaped(s);String[] id={"prev","play","next"};
        for(int i=-1;i<=1;i++)if(n==3||n==2&&i!=0)t.add("namp."+id[i+1],id[i+1],"",k[0]+(i-.5f)*k[3],k[1]-30,k[0]+(i+.5f)*k[3],k[1]+30,Taps.TAP);
        if(s==1)for(int i=phoneShape()?2:0;i<4;i++)t.add("namp.switch"+i,SWITCH[i],switched(i)?"on":"off",switchL()+i*switchW(),208,switchL()+(i+1)*switchW(),252,Taps.TAP);
        float[] g=stage;int side=g[2]>500?130:0;t.add("namp.film",FILM[NAmpCluster.film[s]],"",g[0]+side,g[1],g[0]+g[2]-side,Math.min(g[1]+g[3],390),Taps.TAP);
        t.add("look.prev","previous look","",0,440,14,478,Taps.TAP);t.add("look.next","next look","",786,440,800,478,Taps.TAP);
    }
}
