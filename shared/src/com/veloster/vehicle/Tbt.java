package com.veloster.vehicle;

import java.util.Locale;

/**
 * The stock navigation's turn-by-turn guidance, as it last sent it to the instrument cluster: the text of
 * `dumpsys com.hkmc.micom.cluster` (ClusterService keeps the last values; read by TbtReader with the DUMP permission,
 * which our platform-signed app holds). No Android here, so the parser runs on the host.
 *
 * The display types are the firmware's own names (automotive.jar Navigation$DisplayType, 48 of them). Confirmed on the
 * car (2026-11-12): "NO ROUTE GUIDANCE(COMPASS)" without a route, "DIRECTION TO DESTINATION" with a destination before
 * a turn is due, the SubInfo distance in km although it is labelled METER, the arrival time's minute (time type 1, read as minutes to go until 12-17), and DestName as UTF-16LE
 * bytes after 0xf4 0x00. Not yet seen during guidance (to confirm with `carpi tbt` on a guided drive): the unit of the
 * TBT Info distance and which way Direction counts; read here as metres (km when below 100 with a fraction, like the
 * SubInfo) and as degrees clockwise from straight ahead.
 */
public final class Tbt {
    /** One reading. active = a route is being guided; maneuver = a turn or exit is announced (show the band). */
    public static final class State{
        public final boolean active,maneuver;public final String type,label;public final float direction,metres,destKm;public final String dest;
        /** The arrival time's minute (0-59), -1 none: the SubInfo "minutes" with time type 1 is the clock's minute of the
         *  arrival, not minutes to go (car 12-17: 41 with 30 m left at :40; the stock screen "12.4 km / 2:40 PM").
         *  Time type 3 = none (minutes 255, no route); no other type seen. The hour is not in the dump: eta(). */
        public final int etaMin;
        /** 방면 (owner 12-17): the stock CrossName of a named maneuver, at most two names ("가람IC, 별빛호수공원"), "" none;
         *  road = it is the road turned onto ("은하대로"), shown as it is, else with 방면 (towardText). */
        public final String toward;public final boolean road;
        /** The guidance's mark (mark(type)): 0 = a turn arrow. */
        public final int mark;
        State(boolean active,boolean maneuver,String type,String label,float direction,float metres,float destKm,int etaMin,String dest,String cross){
            this.active=active;this.maneuver=maneuver;this.type=type;this.label=label;this.direction=direction;this.metres=metres;this.destKm=destKm;this.etaMin=etaMin;this.dest=dest;this.mark=mark(type);
            String[] n=cross.trim().split("\\s*,\\s*");String t=n.length>1?n[0]+", "+n[1]:n[0];
            this.toward=t;this.road=n.length==1&&ROAD.matcher(t).matches();}
    }
    /** A road's name, not a place: 은하대로, 별빛산단9길, 가람지하차도, ○○교, ○○터널. */
    static final java.util.regex.Pattern ROAD=java.util.regex.Pattern.compile(".*(로|길|차도|교|터널)");
    public static final State NONE=new State(false,false,"","",Float.NaN,Float.NaN,Float.NaN,-1,"","");
    private static volatile State current=NONE;private static volatile long at;
    /** The last reading, NONE when older than STALE_MS (the reader stopped or the service went away). */
    public static State current(long now){return now-at>STALE_MS?NONE:current;}
    /** Keeps the reading; true when it held the last distance over a sudden 0. A guided maneuver's 0 m right after a
     *  reading of 100 m or more of the same type can't be arrival (1.5 s polls, 100 m = 240 km/h): keep the last distance
     *  until a real one comes (owner 12-17, 0 m while the navi's own pop-up was up). A real arrival counts down under 100 m first. */
    public static boolean set(State s,long now){
        State p=current;boolean hold=s.maneuver&&s.metres==0&&p.maneuver&&p.type.equals(s.type)&&p.metres>=100&&now-at<=STALE_MS;
        if(hold)s=new State(s.active,s.maneuver,s.type,s.label,s.direction,p.metres,s.destKm,s.etaMin,s.dest,s.toward);
        current=s;at=now;return hold;}
    static final long STALE_MS=6000;
    private Tbt(){}

    public static State parse(String dump){
        if(dump==null)return NONE;
        String nav=section(dump,"Navigation Cluster:");if(nav==null)return NONE;
        String info=section(nav,"TBT Info:"),sub=section(nav,"TBT SubInfo:");
        String type=field(info,"Display Type");if(type==null)return NONE;
        String dt=field(info,"Distance");float dir=num(field(info,"Direction")),dist=num(dt),dkm=num(field(sub,"distance"));float mf=num(field(sub,"minutes"));int min=num(field(sub,"time type"))==1&&mf>=0&&mf<60?(int)mf:-1;
        // From 1 km the dump says "1.4 KILO METER" (car 12-17); "1.0 KILO METER" was read as 1 m and showed 0 m at every whole km.
        // A fraction below 100 still reads as km, like the SubInfo.
        String st=field(sub,"distance");if(st!=null&&st.contains("NONE"))dkm/=1000;   // under 1 km to go: "900.0 DISTANCE NONE" in metres (car 12-17)
        if(dt!=null&&dt.contains("unknown"))dist=Float.NaN;   // ARRIVED "65535.15 unknown scale(0x0f)" (11-27): no distance
        if(!Float.isNaN(dist)&&(dt.contains("KILO")||dist<100&&dist!=Math.floor(dist)))dist*=1000;
        // Farther from a maneuver the navi sends a "projection icon" (64 and up), which the firmware's DisplayType table
        // lacks: dumpsys prints "Unknown display type(0x5b)" (seen on the car 2026-11-27 at 600 / 800 m, Distance in metres,
        // matching the SCC NextTurnDist). The icon numbers are the cluster's own (documented by the Gen5W community, see
        // icon()); one with a distance counts as guidance. An icon we can't name shows as the next guidance point.
        int icon=iconCode(type);boolean kr=icon>=0&&!Float.isNaN(dist)&&dist>0;
        boolean active=kr||!(type.startsWith("NO ROUTE")||type.equals("NO INFO")||type.equals("NO SYMBOL")||type.startsWith("Unknown")||type.equals("OFF MAP")||type.equals("OFF ROAD"));
        String label=kr?iconLabel(icon):label(type,dir);
        boolean maneuver=active&&label.length()>0&&!type.startsWith("DIRECTION")&&!type.startsWith("CALC")&&!type.startsWith("RECALC");
        // CrossName (car 2026-11-27): the next maneuver's signpost ("가람IC, 별빛호수공원, 북가람IC, 나래신도시" at UNDERPASS LEFT,
        // "하늘IC, 하늘") or the road turned onto ("은하대로" at U TURN, "별빛산단9길" at TURN). Kept after arrival and still the
        // last maneuver's at a projection icon 400 m off (0x48 before the U-turn), so only with a named maneuver.
        return new State(active,maneuver,type,label,dir,dist,dkm,min,name(0,field(nav,"DestName")),maneuver&&icon<0?name(1,field(nav,"CrossName")):"");
    }
    /** The number in "Unknown display type(0x5b)", or -1. */
    static int iconCode(String t){
        if(t==null||!t.startsWith("Unknown display type"))return -1;int i=t.indexOf("(0x"),j=t.indexOf(')',i+1);
        if(i<0||j<0)return -1;try{return Integer.parseInt(t.substring(i+3,j),16);}catch(NumberFormatException e){return -1;}
    }
    /** The cluster's projection icons, from the Gen5W community's notes on what the stock navigation sends
     *  (Open-HMG/hmgapi-wireless-cp-aa, docs/cluster-turns.md; facts only, no code): 65 straight, 66/71 slight right/left,
     *  67/70 right/left, 68/69 sharp right/left, 72/73 U-turn, 81/82 exit right/left, 86 exit, 96-107 roundabout exits
     *  (one per 45 degrees, counterclockwise; 192-203 the clockwise twins), 112-114 destination ahead/right/left,
     *  172-174 fork / keep right / keep left, 176 ferry. From our car's logs (2026-11-27, the navi engine's own
     *  [PE02] lines and the dumps): 84 a right-hand exit / ramp (closer in it became UNDERPASS LEFT with Direction 90,
     *  the road to the right beside the underpass; 12-17 again, the underpass lane off the route, the right pocket lit),
     *  91 straight into an underpass: the navi engine's [Turn] ico 40 (지하차도 진입, the stock list's arrow into the
     *  tunnel; 43 is its side road) went out as cluster type 91 (12-05 log, 하늘지하차도 "하늘, 나래역"), as the Gen5W
     *  table's 0x5b (NaviTurn). Read as a left-hand exit until 12-17 (owner: "직진인데 왼쪽으로 틀라고 나온다"). The 12-17
     *  icon 91 became UNDERPASS LEFT (its side road) within 400 m: what a near entry looks like is not seen yet.
     *  The exact names are in the navi engine on the map SD (libExSLNavi), not in the firmware images. Others in 83-90: unknown.
     *  {label, arrow degrees clockwise from up}; null when unknown. */
    static Object[] icon(int c){
        switch(c){
            case 65:return new Object[]{"직진",0f};
            case 66:return new Object[]{"오른쪽 방향",45f};case 71:return new Object[]{"왼쪽 방향",-45f};
            case 67:return new Object[]{"우회전",90f};case 70:return new Object[]{"좌회전",-90f};
            case 68:return new Object[]{"급우회전",135f};case 69:return new Object[]{"급좌회전",-135f};
            case 72:case 73:return new Object[]{"유턴",180f};
            case 81:return new Object[]{"오른쪽 출구",45f};case 82:return new Object[]{"왼쪽 출구",-45f};case 86:return new Object[]{"출구",0f};
            case 84:return new Object[]{"오른쪽 진출",45f};case 91:return new Object[]{"지하차도 진입",0f};   // seen on the car
            case 112:return new Object[]{"목적지",0f};case 113:return new Object[]{"목적지 오른쪽",90f};case 114:return new Object[]{"목적지 왼쪽",-90f};
            case 172:return new Object[]{"갈림길",0f};case 173:return new Object[]{"오른쪽 갈림길",30f};case 174:return new Object[]{"왼쪽 갈림길",-30f};
            case 176:return new Object[]{"페리",0f};
        }
        if(c>=96&&c<=107||c>=192&&c<=203){int k=(c>=192?c-96:c)-96;   // 96 straight on .. 107, about 30 degrees apart in the car's set
            return new Object[]{"회전교차로",(float)Math.round(k*360/12f)};}
        return null;
    }
    static String iconLabel(int c){Object[] i=icon(c);return i==null?"다음 안내":(String)i[0];}

    /** 회전 화살표 말고 다른 표시(NaviMarks, owner 12-16): kind*16 + 방향(0 가운데, 1 오른쪽, 2 왼쪽) + 4 시계 방향
     *  회전교차로(192-203). 0 = 회전 화살표(직진 · 회전 · 유턴 · 모르는 번호). */
    public static final int MARK_ROUND=1,MARK_EXIT=2,MARK_FORK=3,MARK_DEST=4,MARK_OVER=5,MARK_UNDER=6,MARK_FERRY=7;
    public static int markKind(int m){return m>>4;}
    /** 1 오른쪽, -1 왼쪽, 0 가운데. */
    public static int markSide(int m){return (m&3)==1?1:(m&3)==2?-1:0;}
    public static boolean markClockwise(int m){return (m&4)!=0;}
    static int mark(int kind,int side){return kind*16+(side>0?1:side<0?2:0);}
    /** The mark for a display type: the projection icons by icon(), the firmware's names by their words. 86 '출구' has no
     *  side: drawn on the right (most KR exits). */
    static int mark(String t){
        if(t==null)return 0;
        if(t.startsWith("Unknown")){int c=iconCode(t);
            if(c>=96&&c<=107)return mark(MARK_ROUND,0);if(c>=192&&c<=203)return mark(MARK_ROUND,0)+4;
            switch(c){case 81:case 84:case 86:return mark(MARK_EXIT,1);case 82:return mark(MARK_EXIT,-1);case 91:return mark(MARK_UNDER,0);
                case 172:return mark(MARK_FORK,0);case 173:return mark(MARK_FORK,1);case 174:return mark(MARK_FORK,-1);
                case 112:return mark(MARK_DEST,0);case 113:return mark(MARK_DEST,1);case 114:return mark(MARK_DEST,-1);
                case 176:return mark(MARK_FERRY,0);}
            return 0;}
        int side=t.contains("RIGHT")?1:t.contains("LEFT")?-1:0;
        if(t.contains("ROUNDABOUT")||t.contains("ROUNABOUT"))return mark(MARK_ROUND,0);
        if(t.startsWith("EXIT")||t.startsWith("PREPARE EXIT"))return mark(MARK_EXIT,side==0?1:side);
        if(t.startsWith("FORK"))return mark(MARK_FORK,side);
        if(t.startsWith("ARRIVED")||t.equals("NEAR DESTINATION"))return mark(MARK_DEST,side);
        if(t.startsWith("OVERPASS"))return mark(MARK_OVER,side==0?1:side);
        if(t.startsWith("UNDERPASS"))return mark(MARK_UNDER,side==0?1:side);
        return 0;
    }

    /** What to do, in a few Korean words, from the firmware's display type (and Direction for a plain turn). */
    static String label(String t,float dir){
        if(t.startsWith("ARRIVED"))return "도착";
        if(t.equals("NEAR DESTINATION"))return "목적지 근처";
        if(t.startsWith("CALC"))return "경로 계산 중";
        if(t.startsWith("RECALC"))return "경로 다시 찾는 중";
        if(t.contains("U TURN"))return "유턴";
        if(t.contains("ROUNDABOUT")||t.contains("ROUNABOUT"))return "회전교차로";
        if(t.contains("SQUARE"))return "광장";
        if(t.startsWith("FORK"))return "갈림길";
        if(t.equals("CHANGE LANE"))return "차로 변경";
        if(t.equals("FOLLOW STREET"))return "직진";
        boolean right=t.contains("RIGHT"),left=t.contains("LEFT");
        if(t.startsWith("EXIT")||t.startsWith("SERVICE")||t.startsWith("PREPARE EXIT"))return right?"오른쪽 출구":left?"왼쪽 출구":"출구";
        if(t.startsWith("OVERPASS"))return right?"오른쪽 고가":"왼쪽 고가";
        if(t.startsWith("UNDERPASS"))return right?"지하차도 옆 왼쪽":"지하차도 옆 오른쪽";   // the side road beside it, not into it (owner 12-17 car): LEFT = the underpass on the left, we keep right
        // OVERPASS LEFT / RIGHT: not seen on the car yet; read as the bridge on that side (to check)
        if(t.startsWith("TURN")||t.startsWith("PREPARE TURN")){
            if(Float.isNaN(dir))return "회전";
            float d=((dir%360)+540)%360-180,a=Math.abs(d);   // -180..180, the bounds as turnArrow: straight under 10°, U-turn from 170°
            if(a<10)return "직진";if(a>=170)return "유턴";   // in between halfway past the icons' 45 / 90 / 135 (12-17 TURN 22.5 read 우회전)
            return a<67.5f?(d>0?"오른쪽 방향":"왼쪽 방향"):a<112.5f?(d>0?"우회전":"좌회전"):d>0?"급우회전":"급좌회전";
        }
        if(t.startsWith("DIRECTION"))return "목적지 방향";
        return "";
    }
    /** Arrow angle for the screen: degrees clockwise from straight up. */
    public static float arrow(State s){
        String t=s.type;
        if(t.startsWith("Unknown")){Object[] i=icon(iconCode(t));return i==null?0:(Float)i[1];}   // a projection icon (see parse)
        if(t.contains("U TURN"))return 180;
        if(t.equals("FOLLOW STREET")||t.equals("CHANGE LANE"))return 0;
        if(!t.startsWith("TURN")&&!t.startsWith("PREPARE TURN")&&!t.contains("ROUNDABOUT")&&!t.contains("ROUNABOUT")&&!t.startsWith("DIRECTION")){
            float u=t.startsWith("UNDERPASS")?-1:1;   // the underpass's side road: away from it (see label)
            if(t.contains("RIGHT"))return 45*u;if(t.contains("LEFT"))return -45*u;return 0;}
        return Float.isNaN(s.direction)?0:s.direction;
    }
    /** 회전 없이 목적지로 가는 구간 (owner 12-18, 시안 A): "DIRECTION TO DESTINATION" with a route (an arrival time; time
     *  type 3 = no route stays hidden) and what is left. Shown as a turn would be: the pin (DEST_MARK), what is left as its
     *  distance, TO_DEST and the arrival time in the 방면's place. Car chip · big view · 내 차 3D card · the phone's HUD. */
    public static boolean toDest(State s){return s.active&&!s.maneuver&&s.type.startsWith("DIRECTION")&&s.destKm>0&&s.etaMin>=0;}
    public static final String TO_DEST="목적지까지";
    public static final int DEST_MARK=MARK_DEST*16;
    /** "14:40": the arrival time from its minute, the nearest such time from now (the hour is not sent); "" none. */
    public static String eta(State s,long wallMs){
        if(s.etaMin<0)return "";java.util.Calendar c=java.util.Calendar.getInstance();c.setTimeInMillis(wallMs);
        return eta(s.etaMin,c.get(java.util.Calendar.HOUR_OF_DAY),c.get(java.util.Calendar.MINUTE));}
    public static String eta(int m,int nowH,int nowM){return String.format(Locale.US,"%d:%02d",(nowH+(m<nowM?1:0))%24,m);}
    /** "도착 14:40" for the band and the phone, "" none. */
    public static synchronized String etaText(State s,long wallMs){
        // the header chip asks every frame (toDest): made again only when the minute, the arrival or the language changes
        String lg=com.veloster.i18n.UiText.language();long k=s.etaMin*100000000L+wallMs/60000;
        if(k==etaKey&&lg==etaLang)return etaMemo;
        String e=eta(s,wallMs),t=e.isEmpty()?"":com.veloster.i18n.UiText.t("도착 %s").replace("%s",e);etaMemo=t;etaKey=k;etaLang=lg;return t;}
    private static String etaMemo="",etaLang;private static long etaKey=Long.MIN_VALUE;
    /** "300 m" / "1.2 km" / "0 m" (owner 12-18: a 0 that Tbt.set does not hold is said as it is) / "" none. */
    public static String distance(float m){
        if(Float.isNaN(m)||m<0)return "";
        return m<1000?String.format(Locale.US,"%d m",Math.round(m/10)*10):String.format(Locale.US,"%.1f km",m/1000);
    }

    /** The block under a heading line (indented lines that follow it), or null. Cut out in one piece, and field() looks in place:
     *  the dump is read every 1.5 s, and a String a line made most of the 109 KB of garbage each time. */
    static String section(String s,String head){
        if(s==null)return null;int i=s.indexOf(head);if(i<0)return null;i=s.indexOf('\n',i);if(i<0)return "";
        int indent=-1,from=0,to=0;
        for(int a=i+1,n=s.length(),z;a<n;a=z+1){
            z=s.indexOf('\n',a);if(z<0)z=n;
            int p=a;while(p<z&&s.charAt(p)==' ')p++;int q=p;while(q<z&&s.charAt(q)<=' ')q++;
            if(q==z)continue;   // an empty line
            if(indent<0){indent=p-a;from=a;}else if(p-a<indent)break;
            to=z;
        }
        return s.substring(from,to);
    }
    /** "Name = value" in a block (trimmed), or null. */
    static String field(String block,String name){
        if(block==null)return null;
        for(int a=0,n=block.length(),z;a<n;a=z+1){
            z=block.indexOf('\n',a);if(z<0)z=n;int e=block.indexOf('=',a);if(e<0)return null;if(e>=z)continue;
            int p=a,q=e;while(p<q&&block.charAt(p)<=' ')p++;while(q>p&&block.charAt(q-1)<=' ')q--;
            if(q-p==name.length()&&block.startsWith(name,p))return block.substring(e+1,z).trim();
        }
        return null;
    }
    static float num(String v){
        if(v==null)return Float.NaN;int i=0;while(i<v.length()&&"-+.0123456789".indexOf(v.charAt(i))>=0)i++;
        try{return i==0?Float.NaN:Float.parseFloat(v.substring(0,i));}catch(NumberFormatException e){return Float.NaN;}
    }
    /** "0xf4 0x00 0xb0 0xc6 ..." → the UTF-16LE text after the 0xf4 0x00 marker. */
    /** "가람IC, 별빛호수공원 방면" / "은하대로" (State.toward as shown), "" none. */
    public static String towardText(State s){return s.toward.isEmpty()?"":s.road?s.toward:com.veloster.i18n.UiText.t("%s 방면").replace("%s",s.toward);}
    /** The header chip's short form: the first name only ("가람IC 방면", "은하대로"), "" none. */
    public static String towardShort(State s){
        if(s.toward.isEmpty())return "";int c=s.toward.indexOf(',');String n=c<0?s.toward:s.toward.substring(0,c);
        return s.road?n:com.veloster.i18n.UiText.t("%s 방면").replace("%s",n);}
    private static final String[] nameHex=new String[2],nameText=new String[2];
    /** utf16 for DestName (0) and CrossName (1): the same bytes through a leg, so the last text again. */
    private static synchronized String name(int slot,String hex){
        if(hex==null)return "";
        if(!hex.equals(nameHex[slot])){nameText[slot]=utf16(hex);nameHex[slot]=hex;}
        return nameText[slot];}
    static String utf16(String hex){
        if(hex==null)return "";String[] p=hex.trim().split("\\s+");
        // a header byte (0xf?) first: DestName "0xf4 0x00" then UTF-16LE, CrossName one "0xf0" (an odd count of bytes)
        int start=p.length>=2&&p[0].length()==4&&p[0].toLowerCase(Locale.US).startsWith("0xf")?p.length%2==1?1:p[1].equalsIgnoreCase("0x00")?2:0:0;
        StringBuilder b=new StringBuilder();
        for(int i=start;i+1<p.length;i+=2){try{int lo=Integer.decode(p[i]),hi=Integer.decode(p[i+1]);int c=hi<<8|lo;if(c==0)break;b.append((char)c);}catch(NumberFormatException e){break;}}
        return b.toString();
    }
}
