package com.veloster.vehicle;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;

/**
 * NEW 표시 (owner 12-24, 안 가: 알약): a small accent pill on what an update brought, until it is opened once.
 *
 * TABLE is the one place: a new screen, look or settings row gets ONE LINE there (docs/ENGINE_UI_RULES.md; NewMarksTest fails
 * for a screen or look without one). No words here: what changed is written in docs/changes.txt only.
 *
 * Marked: a line this install has not known yet and that came after the build it ran before (news_seen, which every release
 * since 업데이트 내역 saves). A first install knows every line at once: no mark. Each app keeps its own (one string, KEY).
 * Gone for good: a screen, a part or a look once shown; a category once opened; a row after the visit that showed it; ☷, ⚙ and
 * a category's mark for the rows inside once passed. Never opened: after 3 updates (one a day counts) and 14 days, both.
 *
 * tick() is called with each frame and is a length check when nothing is left. It only sets dirty: the caller saves state()
 * outside the drawing, by apply(). The rules are plain Java (NewMarksTest); only draw() needs Android.
 */
public final class NewMarks {
    private NewMarks(){}
    /** The preference (car: pit_vehicle_ui, phone: sd). Not a setting: an import leaves it (SettingsBackup.setting). */
    public static final String KEY="new_marks";
    /** SCREEN: a new screen (its tab and tile). PART: new inside an old screen without look dots (its tile). LOOK: a new look
     *  (the tile and its dot). ROW: a settings row (⚙, its category, the row). CAT: a whole category made anew.
     *  VIEW: the list's own buttons, 묶음 | 내 순서 (☷, then the buttons for one opening of the list). */
    static final int SCREEN='s',PART='p',LOOK='l',ROW='r',CAT='c',VIEW='v';
    /** The phone's settings groups, apart from the car's categories. */
    public static final int PHONE=100;
    static final int UPDATES=3,DAYS=14;
    /** One line per new thing: what, its two numbers, and the first build that has it, on the car (test-MMDDx) and on the phone;
     *  null: not in that app. The numbers are saved, so a line's never change. Take lines out from the bottom past MAX. */
    static final Object[][] TABLE={
        {ROW ,SettingsLayout.FX,SettingsLayout.FX_GEAR_WORDS,       "0102b",null},   // 기어 음성: 한국어 · 영어, 수동 단수 (0102a: a switch)
        {ROW ,SettingsLayout.SOUND,SettingsLayout.SOUND_PEDAL,      "1231c",null},   // 페달 반응
        {ROW ,SettingsLayout.MODE,SettingsLayout.MODE_LANE_OFF,     "1230a",null},   // 차로 보조 해제음
        {ROW ,SettingsLayout.MODE,SettingsLayout.MODE_CRUISE,       "1229k",null},   // 크루즈 · 차로
        {ROW ,SettingsLayout.FLOAT,SettingsLayout.F_REAL,          "1229c",null},   // 플로팅: 실제 크기로 보기
        {ROW ,SettingsLayout.RPM,SettingsLayout.RPM_BEEP,           "1228e",null},   // 변속 알림음 RPM
        {ROW ,SettingsLayout.SOUND,SettingsLayout.SOUND_USER,       "1227h",null},   // 엔진 사운드 → 사용자 기여 (1227g: the first three)
        {PART,ClusterPicker.MUSIC,1,                                "1227f","2.69"}, // 라디오 방송 버튼, 랜덤 · 반복
        {ROW ,SettingsLayout.MODE,SettingsLayout.MODE_REAR,         "1227e",null},   // 후방 보기
        {ROW ,SettingsLayout.NAVI,SettingsLayout.NAVI_MAP,          "1227c",null},   // 지도 자주 그리기
        {PART,ClusterPicker.CASSETTE,1,                             "1226e",null},   // 데크 5종
        {ROW ,SettingsLayout.FX,SettingsLayout.FX_TAPE,             "1226e",null},   // 테이프 소리
        {ROW ,SettingsLayout.PAINT,SettingsLayout.PAINT_ICON,       "1226a",null},   // 앱 아이콘
        {ROW ,SettingsLayout.SOUND,SettingsLayout.SOUND_ENGINE,     "1225t",null},   // 트랙 → 레이스카 6기통
        {ROW ,PHONE+4,1,                                            null,"2.58"},    // the same on the phone: 소리 → 엔진음
        {ROW ,SettingsLayout.MODE,SettingsLayout.MODE_OPEN,         "1225q",null},   // 시동 때 계기판 열기
        {VIEW,0,0,                                                  "1225d",null},   // 화면 목록: 묶음 | 내 순서
        {SCREEN,ClusterPicker.CARAUDIO,0,                           "1225c",null},
        {LOOK,ClusterPicker.CLASSIC,4,                              "1223v","2.24"}, // 입체
        {SCREEN,ClusterPicker.TRIPLE,0,                             "1223q","2.18"},
    };
    static final int MAX=20;

    /** One mark left: its line's three numbers, the day it first showed, the updates since, what was passed on the way to it. */
    static final class Left{int kind,a,b,day,updates;boolean road,cat,drawn;String key(){return NewMarks.key(kind,a,b);}}
    private static final Left[] NONE={};
    private static volatile Left[] left=NONE;
    private static String known="";private static long updatedAt;private static int updateDay;
    /** Raised whenever a mark may have gone: part of the header's key. */
    public static volatile int version;
    /** state() is to be saved. */
    public static volatile boolean dirty;
    /** The ☷ previews (the phone) draw the pages without marks. */
    public static volatile boolean quiet;
    /** The screens switched off (bit per screen): nothing of theirs lights ☷. */
    private static long hidden;

    static String key(int kind,int a,int b){return (char)kind+Integer.toString(a)+"."+b;}

    // ---- start ---------------------------------------------------------------------------------------------------
    /** saved: KEY's value, null when there is none; before: this app ran here before (it left its own settings); prev: the newest
     *  build it ran (news_seen), null unknown; order: the screens the saved order names, null none; at: when this build was
     *  installed; day: today, in days. Then dirty says whether state() is to be saved. */
    public static synchronized void load(String saved,boolean before,String prev,int[] order,long at,int day,boolean phone){
        List<Left> l=new ArrayList<Left>();String k="";updatedAt=at;updateDay=day;
        String[] p=saved==null?null:saved.split("\\|",-1);boolean ok=p!=null&&p.length==4;
        if(ok)try{
            long wasAt=Long.parseLong(p[0]);int wasDay=Integer.parseInt(p[1]);k=p[2];
            boolean counts=wasAt!=at&&wasDay!=day;if(!counts){updateDay=wasDay;}
            for(String s:p[3].split(","))if(s.length()>0){String[] f=s.split(":");int dot=f[0].indexOf('.');Left x=new Left();
                x.kind=f[0].charAt(0);x.a=Integer.parseInt(f[0].substring(1,dot));x.b=Integer.parseInt(f[0].substring(dot+1));
                x.day=Integer.parseInt(f[1]);x.updates=Integer.parseInt(f[2])+(counts?1:0);int g=Integer.parseInt(f[3]);x.road=(g&1)!=0;x.cat=(g&2)!=0;
                if(line(x.kind,x.a,x.b,phone)!=null&&!(x.updates>=UPDATES&&day-x.day>=DAYS))l.add(x);}
        }catch(RuntimeException e){ok=false;l.clear();}   // damaged: as a first install, never a wall of marks
        boolean first=saved==null?!before:!ok;if(!ok)k="";
        StringBuilder all=new StringBuilder(k);
        for(Object[] t:TABLE){if(phone&&t[1].equals(PHONE+4)&&!(t[2].equals(1)?SettingsLayout.SYNTHS:SettingsLayout.TRIAL_SOUNDS))continue;   // 폰 소리 is not there yet
            String since=(String)t[phone?4:3];int kind=(Integer)t[0],a=(Integer)t[1],b=(Integer)t[2];String key=key(kind,a,b);
            if(since==null||has(k,key))continue;
            if(all.length()>0)all.append(',');all.append(key);
            if(first||!after(since,prev,phone)||kind==SCREEN&&in(order,a))continue;
            Left x=new Left();x.kind=kind;x.a=a;x.b=b;x.day=day;l.add(x);}
        known=all.toString();left=l.toArray(new Left[l.size()]);version++;dirty=!state().equals(saved);
    }
    /** What to save under KEY. */
    public static synchronized String state(){
        StringBuilder s=new StringBuilder().append(updatedAt).append('|').append(updateDay).append('|').append(known).append('|');String c="";
        for(Left x:left){s.append(c).append(x.key()).append(':').append(x.day).append(':').append(x.updates).append(':').append((x.road?1:0)|(x.cat?2:0));c=",";}
        return s.toString();
    }
    private static boolean has(String csv,String key){return (","+csv+",").contains(","+key+",");}
    private static boolean in(int[] a,int v){if(a!=null)for(int x:a)if(x==v)return true;return false;}
    private static Object[] line(int kind,int a,int b,boolean phone){
        for(Object[] t:TABLE)if((Integer)t[0]==kind&&(Integer)t[1]==a&&(Integer)t[2]==b&&t[phone?4:3]!=null)return t;return null;}
    /** Whether since came after prev, the build this install ran before. A 정식 (v…, the phone's 2.03: v1.35.8's) without KEY is
     *  from before every line, one with KEY knows its own; unknown: so too. */
    static boolean after(String since,String prev,boolean phone){
        try{
            if(prev==null)return true;
            if(phone){if(prev.equals("2.03"))return true;String[] s=since.split("\\."),p=prev.split("\\.");
                return Integer.parseInt(p[0])*1000+Integer.parseInt(p[1])<Integer.parseInt(s[0])*1000+Integer.parseInt(s[1]);}
            if(!prev.startsWith("test-"))return true;
            String p=prev.substring(5);int months=Integer.parseInt(p.substring(0,2))-Integer.parseInt(since.substring(0,2));
            if(Math.abs(months)>6)return months>0;   // no year in the name: 12 before 01
            int d=p.substring(0,4).compareTo(since.substring(0,4));if(d!=0)return d<0;
            return p.length()!=since.length()?p.length()<since.length():p.compareTo(since)<0;   // …z, za
        }catch(RuntimeException e){return true;}
    }

    // ---- what shows a mark ----------------------------------------------------------------------------------------
    private static boolean screen(Left x){return x.kind==SCREEN||x.kind==PART||x.kind==LOOK;}
    private static boolean row(Left x){return x.kind==ROW||x.kind==CAT;}
    /** Its place is there to be opened: a screen that is on, a row this car has. */
    private static boolean there(Left x){
        if(screen(x))return ClusterPicker.has(x.a)&&(hidden&(1L<<x.a))==0;
        if(x.a>=PHONE||x.kind==VIEW)return true;
        if(!SettingsLayout.shown(x.a))return false;
        if(x.kind==CAT)return true;if(x.a==SettingsLayout.SOUND)return SettingsLayout.SYNTHS&&(x.kind!=ROW||SettingsLayout.TRACK);   // 엔진 사운드 has cells, not rows (SoundPane); 트랙 only with them
        for(int p=0,n=SettingsLayout.count(x.a);p<n;p++)if(SettingsLayout.row(x.a,p)==x.b)return true;
        return false;}
    /** Whether a mark is left at all. */
    public static boolean any(){return left.length>0;}
    /** Header tab of screen s. */
    public static boolean tab(int s){for(Left x:left)if(x.kind==SCREEN&&x.a==s)return true;return false;}
    /** Screen s in the list: itself, or something in it. */
    public static boolean tile(int s){for(Left x:left)if(screen(x)&&x.a==s)return true;return false;}
    /** Screen s's look i (its dot). */
    public static boolean look(int s,int i){if(quiet)return false;for(Left x:left)if(x.kind==LOOK&&x.a==s&&x.b==i)return true;return false;}
    /** The list's button ☷. */
    public static boolean list(){for(Left x:left)if(!row(x)&&!x.road&&there(x))return true;return false;}
    /** The list's 묶음 | 내 순서. */
    public static boolean view(){for(Left x:left)if(x.kind==VIEW)return true;return false;}
    /** The settings' button ⚙. */
    public static boolean gear(){for(Left x:left)if(row(x)&&!x.road&&there(x))return true;return false;}
    /** A settings category (the phone: PHONE + group). */
    public static boolean cat(int c){for(Left x:left)if(row(x)&&x.a==c&&!x.cat&&there(x))return true;return false;}
    /** Row i of category c, being drawn: seen, it goes when the category is left. */
    public static boolean row(int c,int i){for(Left x:left)if(x.kind==ROW&&x.a==c&&x.b==i){x.drawn=true;return true;}return false;}

    // ---- opened ---------------------------------------------------------------------------------------------------
    /** What is on the display: screen and its look (-1: none of the dashboard's), or over it the list, or the settings at
     *  category cat (-1: none open). off: the screens switched off. */
    public static void tick(int screen,int look,boolean list,boolean settings,int cat,long off){hidden=off;if(left.length==0)return;
        // the same display as the frame before: nothing to look for (0.07 ms a frame on K88 with every mark left, 12-24)
        long k=((((off*31+screen)*31+look)*31+cat)*31+version)*8+(list?1:0)+(settings?2:0)+(SettingsLayout.diesel?4:0);if(k==ticked)return;
        seen(screen,look,list,settings,cat);ticked=k;}
    private static long ticked;
    private static synchronized void seen(int screen,int look,boolean list,boolean settings,int cat){
        boolean change=false;int gone=0;Left[] l=left;
        for(int i=0;i<l.length;i++){Left x=l[i];boolean drop=false;
            if(x.kind==VIEW){if(list&&!x.road)change=x.road=true;else if(!list&&x.road)drop=true;}
            else if(screen(x)){
                if(list&&!x.road&&there(x))change=x.road=true;
                if(!list&&!settings&&x.a==screen&&(x.kind!=LOOK||x.b==look))drop=true;
            }else{
                boolean here=settings&&cat==x.a;
                if(settings&&!x.road&&there(x))change=x.road=true;
                if(here&&!x.cat&&there(x)){change=x.cat=true;if(x.kind==CAT)drop=true;}
                if(x.drawn&&!here)drop=true;
            }
            if(drop){if(gone++==0)l=l.clone();l[i]=null;}}
        if(gone>0){Left[] n=new Left[l.length-gone];int k=0;for(Left x:l)if(x!=null)n[k++]=x;left=n;}
        if(change||gone>0){version++;dirty=true;}
    }

    // ---- the pill ---------------------------------------------------------------------------------------------------
    /** Units wide (14 high) at k = 1. */
    public static final float W=29;
    private static final RectF R=new RectF();
    /** The pill with its right end at r, its middle at cy; k: units a car px. The same word in both languages; the accent is
     *  the theme's, the ink the one that reads on it. */
    public static void draw(Canvas c,Paint p,float r,float cy,float k){
        Paint.Align was=p.getTextAlign();p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(Look.accent());R.set(r-W*k,cy-7*k,r,cy+7*k);c.drawRoundRect(R,7*k,7*k,p);
        p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(10*k);p.setTextAlign(Paint.Align.CENTER);p.setColor(Look.onAccent());
        c.drawText("NEW",r-W*k/2,cy+3.6f*k,p);p.setTextAlign(was);
    }
}
