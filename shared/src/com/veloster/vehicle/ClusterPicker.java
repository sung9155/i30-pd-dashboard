package com.veloster.vehicle;

/**
 * Every dashboard screen: the header strip's favourites (the screens above the settings' line, see rows), and the list
 * the header's list button (or a long press on the strip) opens: 6 x 7 tiles over the body (grid). Overview, Gauges,
 * Graphs and F1 are VehicleDash flags; the screens after F1 are PitRenderer pages (page(s)). Screens switched off are a
 * bit mask (bit i = screen i): on neither the strip nor the list. Saved by VehicleDash. No Android: host-tested.
 */
public final class ClusterPicker {
    /** Header tab label per screen (short: the tab is 160 px wide). */
    private static final String[] ALL_NAMES={"전체 조망","게이지","그래프","F1","퍼포먼스","레이스","기록","쇼",
        "클래식","레트로","랠리","택시","80년대","HUD","8비트","아케이드","G 원","야간","드래그","엔진","카세트","워프","서킷","람다","에코","RPM","아날로그","신스웨이브","내 차","네온 드라이브","정비","","레트로 9종","출력·토크","음악","","파워트레인","N 에이펙스","부스트","N앰프","트리플 게이지","카오디오"};
    public static final String[] NAMES=SettingsLayout.POWER_ON?ALL_NAMES:java.util.Arrays.copyOf(ALL_NAMES,33);   // 정식: 출력·토크(33)와 그 뒤(음악 34) 없음 — ponytail: 음악을 정식에 올릴 때 33을 WRC처럼 빈 번호로
    /** Second line on each tile. */
    private static final String[] ALL_DESC={"모든 값 한눈에","고른 값 게이지","시간 그래프","F1 스타일 계기판","랩 타이머","변속 표시·음악","주행 기록","쇼 화면",
        "계단 회전 곡선","주황 LCD","흰 네모 숫자","택시 미터기","80년대 디지털","전투기 HUD","8비트 게임","8비트 추격 시점","마찰원","야간 미니멀","드래그 출발 트리",
        "비행기 엔진 계기판","카세트 데크","우주선 워프","GPS 랩 타이머","Λ RPM·속도계","연비·연료비","원형 RPM·다운시프트",
        "크롬 원형 바늘","사이버펑크 네온","3D 차·램프 연동","도트 드라이브 화면","소모품 교환 주기","","레트로 9가지","출력·토크 곡선","앨범 아트·가사","","변속기·단별 RPM","코너·엔진·타이어","부스트 바늘·그래프","스펙트럼·다음 곡·차량 값","바늘 3개·최고값","데크 6종·음량 노브"};
    public static final String[] DESC=java.util.Arrays.copyOf(ALL_DESC,NAMES.length);
    public static final int OVERVIEW=0,GAUGES=1,GRAPHS=2,F1=3,CLASSIC=8,TAXI=11,ARCADE=15,MANUAL=23,ECO=24,TACHO=25,ANALOG=26,NIGHT=17,DRAG=18,CASSETTE=20,CIRCUIT=22,NEON=27,MAINT=30,RETRO8=32,POWER=33,MUSIC=34,TRAIN=36,APEX=37,BOOST=38,NAMP=39,TRIPLE=40,CARAUDIO=41,COUNT=NAMES.length,COLS=6,SLOTS=42;   // MANUAL: the Λ screen (LambdaCluster), 6MT and 7DCT
    /** Screens that are their own Android views over the dashboard (VehicleDash.syncOverlay), not PitRenderer pages. */
    public static final int CAR3D=28,NEON_DRIVE=29;   // 2026-11-27: 내 차 and 네온 드라이브 before WRC, so the stable release (without WRC) has the same numbers
    /** WRC's number on the test build. This build has no WRC: a test build's saved order, mask or screen may hold it, and
     *  it is dropped (validOrder, valid, has). The number stays free so both builds number every other screen the same. */
    static final int TEST_WRC=31;   // 2026-12-02: the WRC screen was removed from the test build too; its number stays a hole, so every other screen keeps its number in both builds (출력·토크 = 33, appended)
    /** 커스텀 화면's number (12-11, removed the same day, owner): a hole like WRC's, so 파워트레인 keeps 36; a saved 35 is dropped. */
    public static final int GONE_CUSTOM=35;
    /** The numbers no screen has in any build. */
    static boolean hole(int s){return s==TEST_WRC||s==GONE_CUSTOM;}
    private static final long HOLES=(1L<<TEST_WRC)|(1L<<GONE_CUSTOM);
    public static final float LEFT=17,TOP=60,TILE_W=121,TILE_H=52,GAP=8;   // 7 rows (owner 12-15: 부스트 made 31 dashboards; was 62 x 6 rows)
    private ClusterPicker(){}
    /** The screens this car has not: 내 차 without a 3D model of the car (CarModel.model3d). On no list, strip, swipe or drive mode;
     *  never saved: the saved order, favourites and mask keep them (orderOf, favOf with the ones before). */
    public static long missing(){return CarModel.current().model3d()?0:1L<<CAR3D;}
    private static boolean missing(int s){return s>=0&&(missing()&(1L<<s))!=0;}
    /** How many screens an order lists in this car. */
    public static int listed(){return LISTED-Long.bitCount(missing());}
    /** The favourites line of the settings' screen list (2026-11-28): the screens above it are the header strip, in this
     *  order; the others are picked from the list (the header's list button). The line is a row of its own among the
     *  screens (LINE; LISTED+1 rows), so dragging a row across it, or the line itself, changes how many are above. */
    public static final int LINE=-1,FAV_DEFAULT=7;
    /** The 미사용 line (2026-11-28): the list's screens switched off sit under it, at the bottom. It stays put; a row
     *  moved across it (a drag, ▲▼, a tap on 사용/미사용) is switched off or on. */
    public static final int OFF=-2;
    /** The known mask joinNew takes: the saved one (null: an install before it, v1.35.8 and older, or old settings put back),
     *  less N앰프 and later when the saved order does not name them. Every save writes the whole order, so a screen it lacks
     *  has never been here; once joined it is in the order, and stays where the owner puts it (owner 12-24). */
    public static long known(Long saved,int[] savedOrder){
        long k=saved==null?ALL:saved;if(savedOrder==null)return k;
        for(int s=NAMP;s<COUNT;s++){boolean in=false;for(int o:savedOrder)if(o==s)in=true;if(!in)k&=~(1L<<s);}
        return k;
    }
    /** Screens an update brought (not in the saved known mask, VehicleDash cluster_known) join the end of the favourites
     *  once, so each gets a header tab (upstream 447e5fe1). Switched-off ones and ones already above the line stay. Moves
     *  them in place (display order) and returns the new favourites count. A screen the owner later puts under the line
     *  stays there: the caller saves known|ALL. */
    public static int joinNew(int[] order,long hidden,int fav,long known){
        int line=validFav(fav);
        for(int s=0;s<COUNT;s++){
            if(!has(s)||(known&(1L<<s))!=0||(hidden&(1L<<s))!=0)continue;
            int i=0;while(i<order.length&&order[i]!=s)i++;
            if(i<line||i==order.length)continue;
            System.arraycopy(order,line,order,line+1,i-line);order[line++]=s;
        }
        return line;
    }
    /** A saved count of favourites: at least one, at most every screen. */
    public static int validFav(int f){return Math.max(1,Math.min(LISTED,f));}
    /** Where the line goes when none is saved (the update that brought it, a new install): under the 7th screen that is
     *  switched on, so screens an owner switched off do not use up the strip; with fewer on, under the last of them. */
    public static int defaultFav(int[] order,long hidden){
        order=validOrder(order);int on=0,last=0;
        for(int i=0;i<LISTED;i++)if((hidden&(1L<<order[i]))==0){last=i;if(++on==FAV_DEFAULT)break;}
        return validFav(last+1);
    }
    /** The settings' list (LISTED+2 rows): the screens in use with the favourites line among them (fav counts the ones in
     *  use above it), the 미사용 line, then the screens switched off, each part in the order's order. */
    public static int[] rows(int[] order,long hidden,int fav){
        order=validOrder(order);fav=validFav(fav);hidden=valid(hidden);int[] r=new int[listed()+2];int n=0,favOn=0,shown=0;long no=missing();
        for(int i=0;i<LISTED;i++)if(((hidden|no)&(1L<<order[i]))==0){if(i<fav)favOn++;}
        favOn=Math.max(1,favOn);
        for(int s:order)if(((hidden|no)&(1L<<s))==0){if(shown++==favOn)r[n++]=LINE;r[n++]=s;}
        if(shown<=favOn)r[n++]=LINE;
        r[n++]=OFF;
        for(int s:order)if((hidden&~no&(1L<<s))!=0)r[n++]=s;
        return r;
    }
    /** The screens under the 미사용 line. */
    public static long hiddenOf(int[] rows){long h=0;boolean off=false;for(int s:rows){if(s==OFF)off=true;else if(off&&s>=0)h|=1L<<s;}return h;}
    public static int favOf(int[] rows){for(int i=0;i<rows.length;i++)if(rows[i]==LINE)return i;return FAV_DEFAULT;}
    public static int[] orderOf(int[] rows){int[] o=new int[LISTED];int k=0;for(int s:rows)if(s>=0&&k<LISTED)o[k++]=s;return o;}
    /** The rows' order with the screens this car has not back behind the one they followed in the order before (old). */
    public static int[] orderOf(int[] rows,int[] old){
        int[] o=orderOf(rows);old=validOrder(old);int n=listed();
        for(int i=0;i<LISTED;i++){if(!missing(old[i]))continue;int at=0;if(i>0)while(o[at++]!=old[i-1]){}
            System.arraycopy(o,at,o,at+1,n++-at);o[at]=old[i];}
        return o;
    }
    /** The favourites count for that order: the rows above the line, and the screens this car has not that were among them. */
    public static int favOf(int[] rows,int[] order,int[] old,int oldFav){
        int f=favOf(rows);if(missing()==0)return f;
        f=index(order,rows[f-1])+1;while(f<LISTED&&missing(order[f])&&starred(old,oldFav,order[f]))f++;return f;
    }
    /** The row at from taken out and put back at to: a drag, ▲▼ (to = from ± 1), 맨 위로 (to = 0), 사용/미사용 (to = the
     *  미사용 line's row). Across the 미사용 line a screen is switched off or on; that line never moves; the favourites line
     *  stays under the first screen and above the 미사용 line; the last screen in use stays. Out of range keeps the rows. */
    public static int[] moveRow(int[] order,long hidden,int fav,int from,int to){
        int[] o=rows(order,hidden,fav);if(from<0||from>=o.length||to<0||to>=o.length||from==to||o[from]==OFF)return o;
        int[] r=o.clone();int t=r[from];
        if(from<to)System.arraycopy(r,from+1,r,from,to-from);else System.arraycopy(r,to,r,to+1,from-to);
        r[to]=t;
        int li=index(r,LINE),oi=index(r,OFF);
        if(li>oi){System.arraycopy(r,oi,r,oi+1,li-oi);r[oi]=LINE;oi++;}   // the favourites line just above the 미사용 line
        if(oi<2)return o;   // no screen left in use
        if(r[0]==LINE){r[0]=r[1];r[1]=LINE;}
        return r;
    }
    private static int index(int[] a,int v){for(int i=0;i<a.length;i++)if(a[i]==v)return i;return -1;}
    public static boolean starred(int[] order,int fav,int s){order=validOrder(order);fav=validFav(fav);for(int i=0;i<fav;i++)if(order[i]==s)return true;return false;}
    /** The header strip: the screens above the line that are switched on. */
    public static int[] bar(int[] order,long hidden,int fav){
        order=validOrder(order);fav=validFav(fav);hidden|=missing();int[] out=new int[fav];int n=0;
        for(int i=0;i<fav;i++)if((hidden&(1L<<order[i]))==0)out[n++]=order[i];
        return java.util.Arrays.copyOf(out,n);
    }
    /** The strip's tabs: the bar, and after it the screen on show when it is not one of them (picked from the list, or
     *  opened by a drive mode), so the strip always shows where you are. */
    public static int[] tabs(int[] order,long hidden,int fav,int cur){
        int[] b=bar(order,hidden,fav);if(!has(cur)||missing(cur))return b;
        for(int s:b)if(s==cur)return b;
        int[] t=java.util.Arrays.copyOf(b,b.length+1);t[b.length]=cur;return t;
    }
    /** Not dashboards: the service log and the two screens you go into. The list keeps them on a row of their own. */
    public static boolean own(int s){return s==MAINT||s==CAR3D||s==NEON_DRIVE||s==MUSIC||s==TRAIN||s==APEX;}   // N 에이펙스 (12-14): the 31st dashboard would push the own row past the 36, it fills that row   // 음악 and 파워트레인 too: a 31st dashboard tile would push this row past the 36
    /** The list's tiles (SLOTS, -1 = empty): the dashboards switched on, in order; then, from the next row, the own kind. */
    public static int[] grid(int[] order,long hidden){
        int[] g=new int[SLOTS];java.util.Arrays.fill(g,-1);int[] shown=slots(order,hidden,false);int n=0;
        for(int s:shown)if(!own(s)&&n<SLOTS)g[n++]=s;
        n=(n+COLS-1)/COLS*COLS;
        for(int s:shown)if(own(s)&&n<SLOTS)g[n++]=s;
        return g;
    }
    /** 묶음 (owner 12-25, 안 가): the list with one kind of screen a row, its name at the left. The saved choice (GROUPS_KEY, the
     *  buttons in the header while the list is open); 내 순서 is the list as it was. The screens' numbers, order, favourites and
     *  what is switched off are the same in both. */
    public static final String GROUPS_KEY="cluster_groups";
    public static volatile boolean groups;
    public static final String[] GROUP_NAMES={"기본 / Group","변속","엔진 값","측정·기록","음악","레트로","콘셉트"};
    /** Every screen in one group, at most COLS in each (ClusterPickerTest: a new screen needs its place here). */
    static final int[][] GROUPS={{0,8,26,17,24,40},{25,23,5,3,4,10},{1,2,33,38,36,19},{22,18,16,37,6,30},{34,20,39,41},{9,32,12,14,15,27},{28,29,13,21,7,11}};
    public static final float G_LEFT=82,G_STEP=118.4f,G_W=112,G_NAME_L=10,G_NAME_W=68;
    public static int groupOf(int s){for(int g=0;g<GROUPS.length;g++)for(int x:GROUPS[g])if(x==s)return g;return GROUPS.length-1;}
    /** For the test: how many screens a group holds, and how many groups hold screen s. */
    public static int[] groupSizes(){int[] n=new int[GROUPS.length];for(int g=0;g<n.length;g++)n[g]=GROUPS[g].length;return n;}
    public static int groupsWith(int s){int n=0;for(int[] g:GROUPS)for(int x:g)if(x==s)n++;return n;}
    /** The choice at a start when none is saved: 묶음 on a new install only; an app that ran here keeps the list it had. */
    public static boolean groupsAtStart(boolean ranBefore){return !ranBefore;}
    /** The list's tiles (SLOTS, -1 = empty) in either look. In 묶음 a group's screens keep the order's order and close up over the
     *  ones switched off; a group with none on has no row. */
    public static int[] grid(int[] order,long hidden,boolean groups){
        if(!groups)return grid(order,hidden);
        int[] g=new int[SLOTS],shown=slots(order,hidden,false);java.util.Arrays.fill(g,-1);int row=0;
        for(int k=0;k<GROUPS.length;k++){int n=0;for(int s:shown)if(groupOf(s)==k&&n<COLS)g[row*COLS+n++]=s;if(n>0)row++;}
        return g;
    }
    public static float left(int i,boolean groups){return groups?G_LEFT+(i%COLS)*G_STEP:left(i);}
    public static float width(boolean groups){return groups?G_W:TILE_W;}
    public static int hit(float x,float y,boolean groups){
        for(int i=0;i<SLOTS;i++){float l=left(i,groups),t=top(i);if(x>=l&&x<=l+width(groups)&&y>=t&&y<=t+TILE_H)return i;}
        return -1;
    }
    /** PitRenderer page of a screen after F1. */
    public static int page(int s){return s-F1;}
    public static float left(int i){return LEFT+(i%COLS)*(TILE_W+GAP);}
    public static float top(int i){return TOP+(i/COLS)*(TILE_H+GAP);}
    /** Tile slot under the point, or -1 (gaps and the header are no tile). */
    public static int hit(float x,float y){
        for(int i=0;i<SLOTS;i++){float l=left(i),t=top(i);if(x>=l&&x<=l+TILE_W&&y>=t&&y<=t+TILE_H)return i;}
        return -1;
    }
    /** Every screen's bit. The hidden mask is a long since 레트로 9종 (screen 32, the 33rd): an int held 32. VehicleDash keeps
     *  it as two int preferences (cluster_hidden: screens 0-31 as before, 31 always clear here, cluster_hidden_hi: 32 and up). */
    public static final long ALL=(COUNT>=64?-1L:(1L<<COUNT)-1)&~HOLES;   // no bit for a test build's WRC nor 커스텀 화면
    /** A saved mask, or 0 (all shown) when it is out of range or hides every screen. */
    public static long valid(long hidden){hidden&=~HOLES;if(POWER>=COUNT)hidden&=COUNT>=64?-1L:(1L<<COUNT)-1;return (hidden&~ALL)!=0||hidden==ALL?0:hidden;}
    /** The mask from its two saved halves, and the halves of a mask. */
    public static long mask(int lo,int hi){return (lo&0xffffffffL)|((long)hi<<32);}
    public static int maskLo(long hidden){return (int)hidden;}
    public static int maskHi(long hidden){return (int)(hidden>>>32);}
    /** Natural display order 0..COUNT-1 (screen numbers; the convenience calls below and host tests). */
    public static int[] naturalOrder(){int[] o=new int[LISTED];for(int i=0;i<LISTED;i++)o[i]=nth(i);return o;}
    /** Default display order (2026-11-27): related screens together — everyday, shift / RPM, track and timing, rally,
     *  retro and themes, then the games and the screens you go into (아케이드, 네온 드라이브, 내 차) last. */
    private static final int[] DEFAULT_ORDER=inBuild(new int[]{0,1,2,8,26,17,24,11,30, 25,23,5,3, 4,33,38,22,18,16,6, 10, 9,12,32,20,19,13,27,21,7, 14,15,29,28,34,36,37,39,40,41});   // 부스트 (38, 12-15) beside 출력·토크; N앰프 (39, from upstream e06f4977), then 트리플 게이지 (40, 12-23) and 카오디오 (41, 12-25) last
    /** The screens of o this build has (정식 without 출력·토크: 33 dropped). */
    private static int[] inBuild(int[] o){int[] w=new int[o.length];int k=0;for(int s:o)if(s<COUNT)w[k++]=s;return java.util.Arrays.copyOf(w,k);}
    /** Bump when DEFAULT_ORDER changes: a saved order from before is replaced by it once (VehicleDash). */
    public static final int ORDER_VERSION=4;   // the same as the test build's (3: screen numbers 28-30 changed there; 4: 정비 30, WRC 31, the saved order kept; 레트로 9종 32 needed no bump: validOrder puts a new screen after a saved order)
    /** A screen this build has (not a test build's WRC, not out of range). */
    public static boolean has(int s){return s>=0&&s<COUNT&&!hole(s);}
    /** A v3 saved order in v4 numbers: WRC 30 -> 31 (test builds), and 정비 (30) right after 택시 (11), or last when 택시 is not in it. */
    public static int[] migrateOrder4(int[] saved){
        if(saved==null)return null;
        int[] o=new int[saved.length+1];int k=0;boolean put=false;
        for(int s:saved){o[k++]=renumber4(s);if(s==11&&!put){o[k++]=MAINT;put=true;}}
        if(!put)o[k++]=MAINT;
        return java.util.Arrays.copyOf(o,k);
    }
    /** A v3 screen number in v4 numbers (only a test build's WRC moved). */
    public static int renumber4(int s){return s==30?TEST_WRC:s;}
    public static long renumberMask4(long m){return (m&~(1L<<30))|((m&(1L<<30))!=0?1L<<TEST_WRC:0);}
    public static int[] defaultOrder(){return DEFAULT_ORDER.clone();}
    /** A saved order repaired to a permutation of 0..COUNT-1 (the default when it is missing or malformed). An order saved
     *  before screens were added keeps its arrangement, with the new screens after it. */
    public static int[] validOrder(int[] o){
        // a whole order passes through uncopied: the header asks on every frame (LISTED is COUNT-1 since WRC left, so "shorter than COUNT" was always true)
        boolean wrc=false;if(o!=null)for(int s:o)if(hole(s)||s>=COUNT)wrc=true;
        if(wrc){int[] w=new int[o.length];int k=0;for(int s:o)if(!hole(s)&&s<COUNT)w[k++]=s;o=java.util.Arrays.copyOf(w,k);}   // a test build's WRC, 커스텀 화면; beta's 출력·토크 on 정식
        if(o!=null&&o.length<LISTED){   // the screens it lacks after it, in number order (an old order: the newer screens)
            boolean[] in=new boolean[COUNT];for(int s:o)if(s>=0&&s<COUNT)in[s]=true;
            int[] w=java.util.Arrays.copyOf(o,COUNT);int k=o.length;for(int i=0;i<COUNT&&k<COUNT;i++)if(!in[i]&&!hole(i))w[k++]=i;o=java.util.Arrays.copyOf(w,k);}
        if(o==null||o.length!=LISTED)return defaultOrder();
        boolean[] seen=new boolean[COUNT];
        for(int s:o){if(!has(s)||seen[s])return defaultOrder();seen[s]=true;}
        return o;
    }
    /** How many screens an order lists: every number below COUNT but the holes. */
    public static final int LISTED=COUNT-Long.bitCount(HOLES&(COUNT>=64?-1L:(1L<<COUNT)-1));
    /** The order as saved: a test build's WRC at the end, so a test build reads it as a whole order and keeps the
     *  arrangement (a short one it fills by position). */
    /** The 화면 choices of a drive mode: the i-th screen of this car in number order, or -1 past the last. */
    public static int pick(int i){for(int s=0;i>=0&&s<COUNT;s++)if(!hole(s)&&!missing(s)&&i--==0)return s;return -1;}
    /** The i-th screen this build has in number order, or -1 past the last. */
    public static int nth(int i){if(i<0||i>=LISTED)return -1;for(int s=0;;s++)if(!hole(s)&&i--==0)return s;}
    /** A saved favourites count read with the saved order: a test build's WRC (or 커스텀 화면) above the line is no favourite here. */
    public static int favOf(int[] savedOrder,int f){
        int n=0;if(savedOrder!=null)for(int i=0;i<Math.min(f,savedOrder.length);i++)if(hole(savedOrder[i]))n++;
        return validFav(f-n);
    }
    public static int[] saved(int[] order){int[] o=java.util.Arrays.copyOf(order,order.length+1);o[order.length]=TEST_WRC;return o;}
    private static int pos(int[] order,int screen){for(int i=0;i<order.length;i++)if(order[i]==screen)return i;return 0;}
    /** Swap the screen at display position i with its neighbour i+d (d = ±1); unchanged at the ends. */
    public static int[] reorder(int[] order,int i,int d){
        order=validOrder(order);int j=i+d;
        if(i<0||i>=order.length||j<0||j>=order.length)return order;
        int t=order[i];order[i]=order[j];order[j]=t;return order;
    }
    /** The screen at display position from taken out and put back at position to (a dragged row); out of range keeps the order. */
    public static int[] move(int[] order,int from,int to){
        order=validOrder(order);if(from<0||from>=order.length||to<0||to>=order.length||from==to)return order;
        int t=order[from];
        if(from<to)System.arraycopy(order,from+1,order,from,to-from);else System.arraycopy(order,to,order,to+1,from-to);
        order[to]=t;return order;
    }
    /** The shown screen after cur in display order, wrapping; cur itself when it is the only one. */
    public static int next(int[] order,int cur,long hidden){
        order=validOrder(order);hidden|=missing();int at=pos(order,cur);
        for(int k=1;k<=order.length;k++){int s=order[(at+k)%order.length];if((hidden&(1L<<s))==0)return s;}
        return cur;
    }
    /** The shown screen before cur in display order, wrapping; cur itself when it is the only one. */
    public static int prev(int[] order,int cur,long hidden){
        order=validOrder(order);hidden|=missing();int at=pos(order,cur);
        for(int k=1;k<=order.length;k++){int s=order[((at-k)%order.length+order.length)%order.length];if((hidden&(1L<<s))==0)return s;}
        return cur;
    }
    /** A swipe on the body: next / prev, but past 내 차 and 네온 드라이브 (owner 12-14, M1): their own views take a drag (the
     *  car turns, the road ignores it), so a swipe in would be stuck there. The list and the header still open them. */
    public static int swipe(int[] order,int cur,long hidden,boolean forward){
        long skip=hidden|(1L<<CAR3D)|(1L<<NEON_DRIVE);
        return forward?next(order,cur,skip):prev(order,cur,skip);
    }
    // Natural-order convenience for callers that keep the default order (drive-mode logic, host tests).
    public static int next(int cur,long hidden){return next(naturalOrder(),cur,hidden);}
    public static int prev(int cur,long hidden){return prev(naturalOrder(),cur,hidden);}
    public static int[] slots(long hidden,boolean editing){return slots(naturalOrder(),hidden,editing);}
    public static int shown(int s,long hidden){return shown(naturalOrder(),s,hidden);}
    /** Drive modes with a screen of their own, in settings order (CLU13 codes), and their default screens (-1 = 원래 화면). */
    public static final int[] MODES={3,0,1},MODE_DEFAULT={-1,-1,F1};   // ECO · NORMAL · SPORT, as 테마's 주행 모드 따라가기 (owner 12-14)
    public static final String[] MODE_NAMES={"ECO","NORMAL","SPORT"};
    /** Slot of a CLU13 mode code in MODES, or -1. */
    public static int modeSlot(int mode){for(int i=0;i<MODES.length;i++)if(MODES[i]==mode)return i;return -1;}
    /** A saved mode screen: a screen index, or -1 (원래 화면) when out of range. */
    public static int validTarget(int s){return has(s)?s:-1;}
    /**
     * Mode screen option: a change of drive mode opens that mode's screen (targets[modeSlot], when shown); a mode set to
     * 원래 화면 (-1) brings back the screen from before the first jump, unless the driver moved off the mode screen
     * meanwhile. state = {screen, back (-1 none)}; mode codes are CLU13's (0 NORMAL, 1 SPORT, 3 ECO, -1 unknown).
     * Only a change between two known modes moves anything.
     */
    public static int[] onMode(int prev,int mode,int screen,int back,long hidden,int[] targets){
        if(prev<0||mode<0||prev==mode)return new int[]{screen,back};
        int from=target(prev,hidden,targets),to=target(mode,hidden,targets);
        if(back>=0&&from>=0&&screen!=from)back=-1;   // driver left the screen a jump opened: keep their choice
        if(to>=0)return new int[]{to,back>=0?back:screen};
        if(back>=0)return new int[]{shown(back,hidden),-1};
        return new int[]{screen,back};
    }
    /** The mode's screen, or -1 for 원래 화면, an unknown mode or a hidden screen. */
    private static int target(int mode,long hidden,int[] targets){
        int k=modeSlot(mode),s=k<0?-1:validTarget(targets[k]);
        return s>=0&&((hidden|missing())&(1L<<s))==0?s:-1;
    }
    /** s when shown, else the next shown screen in display order (전체 조망 when all it has are off and s is not this car's). */
    public static int shown(int[] order,int s,long hidden){int r=((hidden|missing())&(1L<<s))==0?s:next(order,s,hidden);return missing(r)?OVERVIEW:r;}
    /** Flip screen s; the last shown screen stays shown. */
    public static long toggle(long hidden,int s){long h=hidden^(1L<<s);return (h|missing())==ALL?hidden:h;}
    /** Screens in display order: the shown ones, or all of them while editing. */
    public static int[] slots(int[] order,long hidden,boolean editing){
        order=validOrder(order);if(editing)hidden=0;hidden|=missing();
        int n=0;for(int s:order)if((hidden&(1L<<s))==0)n++;
        int[] out=new int[n];n=0;
        for(int s:order)if((hidden&(1L<<s))==0)out[n++]=s;
        return out;
    }
}
