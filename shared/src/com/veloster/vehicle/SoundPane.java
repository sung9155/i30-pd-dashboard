package com.veloster.vehicle;

import java.util.ArrayList;
import java.util.List;

/**
 * 설정 → 엔진 사운드의 배치 (owner 12-23, 안 가): 탭 넷(엔진 · 자주 쓰는 것 · 세부 · 재생 설정, owner 12-25)과 늘 보이는 아래 바(켬/끔 · 크기 · 미리듣기).
 * One list of cells for every tab: PitRenderer draws the shown ones, VehicleDash hits them, "rows" · "tap" · "ui" · "press" read
 * them. Nothing scrolls. Made again only when the engine or what it can use changes (cells()), so a frame allocates nothing.
 * No Android: host-tested (SoundPaneTest).
 */
public final class SoundPane {
    private SoundPane(){}
    public static final int ENGINE=0,TUNE=1,PLAY=2;
    public static final String[] FINE={"자주 쓰는 것","세부"},TABS={"엔진",FINE[0],FINE[1],"재생 설정"};
    /** The families' chips, left to right (SynthSet kinds). */
    public static int[] kinds(){return SettingsLayout.TRACK?new int[]{SynthSet.A,SynthSet.B,SynthSet.OLD}:new int[]{SynthSet.A,SynthSet.OLD};}
    /** What is open: the tab, the family whose engines are listed (a look only: a tile picks), 자주 쓰는 것 / 세부. */
    public static volatile int tab,fam=SynthSet.A,fine;
    /** The open one of TABS, and opening the k-th: 자주 쓰는 것 and 세부 are TUNE's two (fine). */
    public static int at(){return tab==ENGINE?0:tab==PLAY?3:1+fine;}
    public static void go(int k){tab=k==0?ENGINE:k==3?PLAY:TUNE;if(tab==TUNE)fine=k-1;}
    /** The pane opens on the engine that plays. */
    public static void open(){tab=ENGINE;fine=0;fam=SettingsLayout.soundKind();}
    public static void open(int old){open();if(fam==SynthSet.OLD&&SettingsLayout.user(old))fam=USER;}
    /** The chip after them: the 사용자 기여 engines. Only a list of its own (fam): they are 기존 소리's kind, numbered on from its. */
    public static final int USER=3;

    public static final int TAB=0,CHIP=1,TILE=2,WIDE=3,CARD=4,SLIDE=5,SWITCH=6,STEP=7,CYCLE=8,RESET=9,NOTE=10,LISTEN=11;
    public static final class Cell {
        /** row: SettingsLayout.SOUND_* or SOUND_SYN + SynthSet.Row.at; in: the tab it is on (-1 always); sub: ENGINE its chip, TUNE 0 자주 쓰는 것 / 1 세부 (-1 any). */
        public final int type,row,in,sub;public final float l,t,r,b;
        public String name,note;
        /** TAB, CHIP: which one. TILE: the family and its engine. CHIP of a family: count = its engines. */
        public int kind,k,count;
        /** Choices: names and their cells (left of the first, top, width of one, height). */
        public String[] seg;public float sl,st,sw,sh;
        /** SLIDE, STEP. */
        public int min,max,step,def;
        Cell(int type,int row,int in,int sub,float l,float t,float r,float b,String name){this.type=type;this.row=row;this.in=in;this.sub=sub;this.l=l;this.t=t;this.r=r;this.b=b;this.name=name;}
        public boolean shown(){return (in<0||in==tab)&&(sub<0||sub==(in==ENGINE?fam:fine));}
        /** Opens the tab (and chip) it is on ("tap" from anywhere). */
        public void show(){if(in>=0){tab=in;if(sub>=0){if(in==ENGINE)fam=sub;else fine=sub;}}}
        public boolean in(float x,float y){return x>=l&&x<=r&&y>=t&&y<=b;}
        // SLIDE: − , the bar between, +
        public float minusL(){return type==STEP?l:l+8;}
        public float plusL(){return type==STEP?r-PM_W:r-8-PM_W;}
        public float pmT(){return (t+b)/2-PM_H/2;}
        public float barL(){return l+PM_W+18;}
        public float barR(){return r-PM_W-18;}
        public float barX(int v){return barL()+(barR()-barL())*(v-min)/(max-min);}
        public int barAt(float x){float f=Math.max(0,Math.min(1,(x-barL())/(barR()-barL())));return Math.max(min,Math.min(max,min+Math.round(f*(max-min)/step)*step));}
        public int stepped(int v,int part){return Math.max(min,Math.min(max,part==MINUS?v-step:v+step));}
        public float segL(int i){return sl+i*sw;}
        /** The part under a point inside it: a choice's index, MINUS / PLUS / BAR, 0 for a plain button; -1: nothing there. */
        public int part(float x,float y){
            if(!in(x,y))return -1;
            if(seg!=null){if(x<sl||x>=sl+seg.length*sw||y<st-5||y>st+sh+5)return -1;return (int)((x-sl)/sw);}
            if(type==SLIDE)return x<l+PM_W+10?MINUS:x>r-PM_W-10?PLUS:BAR;
            if(type==STEP)return x<l+PM_W+4?MINUS:x>r-PM_W-4?PLUS:-1;
            return type==NOTE?-1:0;}
        /** "ui" · "press" key. */
        public String key(){
            switch(type){case TAB:return "sound.tab"+k;case CHIP:return "sound.kind"+kind;case TILE:return "SOUND_ENGINE."+kind+"."+k;case NOTE:return "sound.note";}
            SoundSettings.Row s=SettingsLayout.synth(SettingsLayout.SOUND,row);return s!=null?s.key:row==SettingsLayout.SOUND_PLACE?"SOUND_PLACE":row==SettingsLayout.SOUND_REV?"SOUND_REV":row==SettingsLayout.SOUND_BASS?"SOUND_BASS":TestShortcut.key(SettingsLayout.class,row,"SOUND_");}
    }
    public static final int MINUS=101,PLUS=102,BAR=103;
    public static final float PM_W=52,PM_H=46,G=6,L=SettingsLayout.PANE_L,R=SettingsLayout.PANE_R,TAB_T=SettingsLayout.TOP,TAB_H=44,CHIP_T=110,CHIP_H=40,BODY=156,BODY_B=404,BAR_T=410,BAR_B=SettingsLayout.BOTTOM,ROW=56;

    private static Cell[] made;private static int mKind=-1,mA,mB,mMode,mOld;private static boolean mCar;
    /** Every cell for the values v (SynthSet.vals) and the old sounds' engine. */
    public static Cell[] cells(int[] v,int old){
        int k=v[SynthSet.KIND.at],a=v[SynthSet.ENGINE_A.at],b=v[SynthSet.ENGINE_B.at],m=v[SynthSet.MODE.at];boolean car=SettingsLayout.soundMyCar;
        if(made==null||k!=mKind||a!=mA||b!=mB||m!=mMode||old!=mOld||car!=mCar){made=make(v,old);mKind=k;mA=a;mB=b;mMode=m;mOld=old;mCar=car;}
        return made;}
    /** The shown cell under a point, null: none. */
    public static Cell hit(Cell[] cs,float x,float y){for(Cell c:cs)if(c.shown()&&c.in(x,y))return c;return null;}

    private static Cell add(List<Cell> l,Cell c){l.add(c);return c;}
    private static float col(int n,int i){return L+i*((R-L-G*(n-1))/n+G);}
    private static float w(int n){return (R-L-G*(n-1))/n;}
    private static Cell seg(Cell c,String[] names,float l,float t,float w,float h){c.seg=names;c.sl=l;c.st=t;c.sw=w;c.sh=h;return c;}
    private static Cell[] make(int[] v,int old){
        List<Cell> o=new ArrayList<Cell>();int kind=v[SynthSet.KIND.at];
        // the bar under every tab: 끔 · 계기판 · 항상, 크기, 미리듣기
        seg(add(o,new Cell(WIDE,SettingsLayout.SOUND_ON,-1,-1,L,BAR_T,404,BAR_B,"엔진 사운드")),SettingsLayout.TRI,L+10,BAR_T+11,66,40);
        range(add(o,new Cell(STEP,SettingsLayout.SOUND_VOLUME,-1,-1,414,BAR_T,602,BAR_B,"소리 크기")),0);
        add(o,new Cell(LISTEN,SettingsLayout.SOUND_REV,-1,-1,630,BAR_T+8,R-8,BAR_B-8,"미리듣기"));
        for(int i=0;i<TABS.length;i++)add(o,new Cell(TAB,-1,-1,-1,col(TABS.length,i),TAB_T,col(TABS.length,i)+w(TABS.length),TAB_T+TAB_H,TABS[i])).k=i;
        // 엔진: a chip lists a family, a tile picks the family and the engine at once
        if(!SettingsLayout.SYNTHS){float h=54;   // 정식: one family, no chips
            for(int e=0;e<SettingsLayout.engines();e++){float x=col(3,e%3),y=CHIP_T+(e/3)*(h+G);int id=SettingsLayout.engineAt(e);
                Cell q=add(o,new Cell(TILE,SettingsLayout.SOUND_ENGINE,ENGINE,-1,x,y,x+w(3),y+h,SettingsLayout.engineName(id)));q.kind=SynthSet.OLD;q.k=id;}}
        else for(int i=0,ks=kinds().length,fs=ks+(SettingsLayout.TRIAL_SOUNDS?1:0);i<fs;i++){int f=i<ks?kinds()[i]:USER;Cell c=add(o,new Cell(CHIP,SettingsLayout.SOUND_KIND,ENGINE,-1,col(fs,i),CHIP_T,col(fs,i)+w(fs),CHIP_T+CHIP_H,f==USER?"사용자 기여":SynthSet.KINDS[f]));c.kind=f;c.k=i;
            if(f==USER){c.count=SettingsLayout.USER_NAMES.length;
                for(int e=0;e<c.count;e++){float x=col(3,e%3),y=BODY+(e/3)*(74+G);Cell q=add(o,new Cell(TILE,SettingsLayout.SOUND_ENGINE,ENGINE,USER,x,y,x+w(3),y+74,SettingsLayout.USER_NAMES[e]));
                    q.kind=SynthSet.OLD;q.k=SettingsLayout.USER_FIRST+e;q.note=SettingsLayout.USER_NOTES[e];}
                float y=BODY+(c.count+2)/3*(74+G);add(o,new Cell(NOTE,-1,ENGINE,USER,L,y,R,y+54,"사용자 기여 · 인치범")).note="이 소리들을 보내 준 분";   // who sent them; on the chip it would shrink to 10 px
                continue;}
            int n=c.count=f==SynthSet.OLD?SettingsLayout.engines():SynthSet.engine(f).names.length,cols=f==SynthSet.OLD?4:3;float h=f==SynthSet.OLD?44:n>9?57:74;
            for(int e=0;e<n;e++){float x=col(cols,e%cols),y=BODY+(e/cols)*(h+G);int id=f==SynthSet.OLD?SettingsLayout.engineAt(e):e;
                Cell q=add(o,new Cell(TILE,SettingsLayout.SOUND_ENGINE,ENGINE,f,x,y,x+w(cols),y+h,f==SynthSet.OLD?SettingsLayout.engineName(id):SynthSet.engine(f).names[e]));
                q.kind=f;q.k=id;if(f!=SynthSet.OLD)q.note=SynthSet.about(f,e);}}
        // 자주 쓰는 것 · 세부: only what this engine uses
        float y=CHIP_T;
        if(kind==SynthSet.OLD&&SettingsLayout.soundUnused(SettingsLayout.SOUND_MIX,old)){   // a recording, 차분한 순정+: finished sounds
            Cell n=add(o,new Cell(NOTE,-1,TUNE,-1,L,CHIP_T,R,CHIP_T+54,"엔진 조절 없음"));n.note="완성된 소리 · 스피커 설정만";
            y=CHIP_T+60;int i=0;
            if(!SettingsLayout.soundUnused(SettingsLayout.SOUND_BASS,old))bass(o,0,i++,y);
            loud(o,0,i,y);
        }else{
            if(kind==SynthSet.OLD){
                if(!SettingsLayout.soundUnused(SettingsLayout.SOUND_EXHAUST,old))wide(o,SettingsLayout.SOUND_EXHAUST,"배기",SettingsLayout.SOUND_EXHAUSTS,92);
                else add(o,new Cell(NOTE,-1,TUNE,0,L,CHIP_T,R,CHIP_T+54,"배기 · 변속 소리 포함")).note="이 엔진에 맞춘 소리";
                int i=0;
                for(int r=SettingsLayout.SOUND_MIX;r<=SettingsLayout.SOUND_BOV;r++)if(!SettingsLayout.soundUnused(r,old))oldSlide(o,r,0,i++,CHIP_T+60);
                i=0;if(!SettingsLayout.soundUnused(SettingsLayout.SOUND_BASS,old))bass(o,1,i++,y);for(int r=SettingsLayout.SOUND_POP_LEN;r<=SettingsLayout.SOUND_BUBBLE;r++)if(!SettingsLayout.soundUnused(r,old))oldSlide(o,r,1,i++,y);
                if(!SettingsLayout.soundUnused(SettingsLayout.SOUND_LAUNCH,old))add(o,half(SWITCH,SettingsLayout.SOUND_LAUNCH,1,i++,y,"런치 소리")).note="N · 주차 브레이크 · 브레이크 2번 + 2초";
                if(!SettingsLayout.soundUnused(SettingsLayout.SOUND_LOUD,old))loud(o,1,i++,y);y+=3*(ROW+G);
            }else{int i=0;float h=SynthSet.main(v).length>7?54:ROW;   // 2.0 직렬 4기통 and the race car have more: four rows
                for(SoundSettings.Row q:SynthSet.main(v))if(q.kind==SoundSettings.CHOICE)wide(o,q,q.names.length>3?76:84);else slide(o,q,0,i++,CHIP_T+60,h);
                int c=0;
                for(SoundSettings.Row q:SynthSet.fine(v))if(q.kind==SoundSettings.CHOICE){Cell x=card(o,q,c++,y,TUNE,1);if(q==SynthSet.BASS)x.note="줄이면 덜 붕붕";}
                y+=(c+1)/2*(CARD_H+G);i=0;for(SoundSettings.Row q:SynthSet.fine(v))if(q.kind==SoundSettings.RANGE)slide(o,q,1,i++,y,ROW);
                y+=i/2*(ROW+G);
            }
            float x=kind==SynthSet.OLD?L:col(2,1);   // a synthesizer's: beside its last slider
            Cell c=add(o,new Cell(RESET,SettingsLayout.SOUND_RESET,TUNE,1,x,y,R,y+ROW,"기본값으로"));c.note=kind==SynthSet.A?"이 엔진만":kind==SynthSet.B?"트랙 엔진 모두":SettingsLayout.SYNTHS?"기존 엔진 모두":"모든 엔진";
        }
        // 재생 설정
        y=CHIP_T;
        cardOf(o,SettingsLayout.SOUND_PLACE,"스피커",SettingsLayout.SOUND_PLACES,0,y,PLAY,-1);
        cardOf(o,SettingsLayout.SOUND_YIELD,"안내·통화 양보",SettingsLayout.SOUND_YIELDS,1,y,PLAY,-1).note="통화는 늘 멈춤";
        cardOf(o,SettingsLayout.SOUND_BOOST,"속도 따라 키우기",SettingsLayout.SOUND_BOOSTS,2,y,PLAY,-1).note="40~110 km/h";
        cardOf(o,SettingsLayout.SOUND_FAST,"반응 속도",SettingsLayout.SOUND_SPEEDS,3,y,PLAY,-1).note="끊기면 보통으로";
        y+=2*(CARD_H+G);
        card(o,SynthSet.PEDAL,0,y,PLAY,-1).note="음색 · 발 뗄 때 소리";
        range(add(o,new Cell(SLIDE,SettingsLayout.SOUND_LEAD,PLAY,-1,col(2,1),y,R,y+CARD_H,"지연 보정")),5);y+=CARD_H+G;
        add(o,new Cell(CYCLE,SettingsLayout.SOUND_ROUTE,PLAY,-1,L,y,R,y+54,"출력 경로")).note="시험 · 다른 헤드유닛용";
        return o.toArray(new Cell[0]);
    }
    private static final float CARD_H=72;
    /** The k-th − / + setting of the old sounds (SoundSettings.SOUND_KEYS). */
    private static Cell range(Cell c,int k){c.min=SettingsLayout.SOUND_MIN[k];c.max=SettingsLayout.SOUND_MAX[k];c.step=SettingsLayout.SOUND_STEP[k];c.def=SettingsLayout.SOUND_DEFAULT[k];return c;}
    private static Cell half(int type,int row,int sub,int i,float y,String name){return half(type,row,sub,i,y,ROW,name);}
    private static Cell half(int type,int row,int sub,int i,float y,float h,String name){float x=col(2,i%2),t=y+(i/2)*(h+G);return new Cell(type,row,TUNE,sub,x,t,x+w(2),t+h,name);}
    private static void oldSlide(List<Cell> o,int row,int sub,int i,float y){int k=row-SettingsLayout.SOUND_VOLUME;range(add(o,half(SLIDE,row,sub,i,y,SoundSettings.SOUND_NAMES[k])),k);}
    private static void slide(List<Cell> o,SoundSettings.Row s,int sub,int i,float y,float h){Cell c=add(o,half(SLIDE,SettingsLayout.SOUND_SYN+s.at,sub,i,y,h,s.name));c.min=s.min;c.max=s.max;c.step=s.step;c.def=s.def;}
    /** 저음: its steps in BASS_HZ. */
    private static void bass(List<Cell> o,int sub,int i,float y){Cell c=add(o,half(SLIDE,SettingsLayout.SOUND_BASS,sub,i,y,"저음"));c.max=SettingsLayout.BASS_HZ.length-1;c.step=1;c.def=SettingsLayout.bassIndex(SettingsLayout.BASS_DEFAULT);}
    private static void loud(List<Cell> o,int sub,int i,float y){add(o,half(SWITCH,SettingsLayout.SOUND_LOUD,sub,i,y,"음악 중 크게")).note="음악 스피커로 나올 때";}
    private static void wide(List<Cell> o,SoundSettings.Row s,float w){wide(o,SettingsLayout.SOUND_SYN+s.at,s.name,s.names,w);}
    private static void wide(List<Cell> o,int row,String name,String[] names,float w){seg(add(o,new Cell(WIDE,row,TUNE,0,L,CHIP_T,R,CHIP_T+54,name)),names,R-9-names.length*w,CHIP_T+7,w,40);}
    private static Cell card(List<Cell> o,SoundSettings.Row s,int i,float y,int in,int sub){return cardOf(o,SettingsLayout.SOUND_SYN+s.at,s.name,s.names,i,y,in,sub);}
    private static Cell cardOf(List<Cell> o,int row,String name,String[] names,int i,float y,int in,int sub){
        float x=col(2,i%2),t=y+(i/2)*(CARD_H+G),w=w(2);return seg(add(o,new Cell(CARD,row,in,sub,x,t,x+w,t+CARD_H,name)),names,x+11,t+27,(w-22)/names.length,36);}
}
