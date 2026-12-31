import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.HeaderTabs;

/** Screen list behind the header tabs: 6 x 6 tiles (the last is the edit button), hidden screens, stepping. */
public final class ClusterPickerTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        noModel();
        final int P=com.veloster.vehicle.SettingsLayout.POWER_ON?1:0;   // 정식 (POWER_ON false): no 출력·토크, 33 is no screen, every other number the same
        check(ClusterPicker.COUNT==33+9*P&&ClusterPicker.NAMES.length==ClusterPicker.COUNT&&ClusterPicker.DESC.length==ClusterPicker.COUNT&&ClusterPicker.POWER==33&&(P==0?!ClusterPicker.has(33)&&ClusterPicker.validTarget(33)==-1:ClusterPicker.NAMES[ClusterPicker.POWER].equals("출력·토크")&&ClusterPicker.MUSIC==34&&ClusterPicker.NAMES[ClusterPicker.MUSIC].equals("음악")&&ClusterPicker.own(ClusterPicker.MUSIC)&&ClusterPicker.GONE_CUSTOM==35&&!ClusterPicker.has(35)&&ClusterPicker.validTarget(35)==-1&&ClusterPicker.NAMES[35].isEmpty()&&ClusterPicker.TRAIN==36&&ClusterPicker.NAMES[ClusterPicker.TRAIN].equals("파워트레인")&&ClusterPicker.own(ClusterPicker.TRAIN)&&ClusterPicker.BOOST==38&&ClusterPicker.NAMES[ClusterPicker.BOOST].equals("부스트")&&ClusterPicker.NAMP==39&&ClusterPicker.NAMES[ClusterPicker.NAMP].equals("N앰프")),"41 screens (33 on 정식: no 출력·토크, 음악, 커스텀 화면, 파워트레인, N 에이펙스, 부스트, N앰프), one name and line each");
        check(ClusterPicker.NAMES[ClusterPicker.ECO].equals("에코")&&ClusterPicker.NAMES[ClusterPicker.TACHO].equals("RPM")&&ClusterPicker.TACHO==25,"에코, then the RPM screen");
        check(ClusterPicker.ANALOG==26&&ClusterPicker.NEON==27&&ClusterPicker.NAMES[ClusterPicker.NEON].equals("신스웨이브")&&ClusterPicker.RETRO8==32&&ClusterPicker.NAMES[ClusterPicker.RETRO8].equals("레트로 9종")&&!ClusterPicker.has(31)&&ClusterPicker.LISTED==32+8*P,"아날로그, 신스웨이브 after RPM; 레트로 9종 32, the test build's WRC number 31 free");
        check(ClusterPicker.CAR3D==28&&ClusterPicker.NEON_DRIVE==29&&ClusterPicker.NAMES[ClusterPicker.CAR3D].equals("내 차")&&ClusterPicker.NAMES[ClusterPicker.NEON_DRIVE].equals("네온 드라이브"),"내 차 and 네온 드라이브 last (their own views)");
        check(ClusterPicker.RETRO8==32&&ClusterPicker.POWER==ClusterPicker.COUNT-9*P&&ClusterPicker.NAMES[ClusterPicker.RETRO8].equals("레트로 9종")&&ClusterPicker.NAMES[9].equals("레트로"),"레트로 9종 (upstream's 레트로 tab) after every older number; our 레트로 keeps its name");
        check(ClusterPicker.LISTED<=ClusterPicker.SLOTS&&ClusterPicker.COUNT<=64,"every screen has a tile, and the hidden mask (bit per screen) fits a long");
        check(ClusterPicker.mask(1<<31,1)==((1L<<31)|(1L<<32))&&ClusterPicker.maskLo((1L<<31)|(1L<<32))==(1<<31)&&ClusterPicker.maskHi((1L<<31)|(1L<<32))==1&&ClusterPicker.mask(5,0)==5L,"the mask is saved as two ints: a saved 32-screen mask reads back unchanged");
        check(ClusterPicker.NAMES[ClusterPicker.MANUAL].equals("람다"),"the 람다 (twin Λ) screen before it");
        {int[] old=new int[23];for(int i=0;i<23;i++)old[i]=22-i;int[] o=ClusterPicker.validOrder(old);
         check(o.length==32+8*P&&o[0]==22&&o[22]==0&&o[23]==23&&o[24]==24&&o[25]==25&&o[29]==29&&o[30]==30&&o[31]==32&&(P==0||o[32]==33&&o[33]==34&&o[34]==36&&o[35]==37&&o[36]==38&&o[37]==39&&o[38]==40&&o[39]==41),"an order saved with 23 screens keeps its arrangement, the newer screens last (no 31)");}
        {int[] old=new int[22];for(int i=0;i<22;i++)old[i]=21-i;int[] o=ClusterPicker.validOrder(old);
         check(o.length==32+8*P&&o[0]==21&&o[21]==0&&o[22]==22&&o[23]==23&&o[24]==24&&o[25]==25,"an order saved with 22 screens keeps its arrangement, the new screens last");}
        {int[] old=new int[26];for(int i=0;i<26;i++)old[i]=25-i;int[] o=ClusterPicker.validOrder(old);
         check(o.length==32+8*P&&o[0]==25&&o[25]==0&&o[26]==26&&o[27]==27&&o[28]==28&&o[29]==29,"an order saved with 26 screens keeps its arrangement, 아날로그 to 내 차 after it");}
        {int[] old=new int[28];for(int i=0;i<28;i++)old[i]=27-i;int[] o=ClusterPicker.validOrder(old);
         check(o.length==32+8*P&&o[0]==27&&o[27]==0&&o[28]==28&&o[29]==29&&o[30]==30&&o[31]==32&&(P==0||o[32]==33&&o[33]==34&&o[34]==36&&o[35]==37&&o[36]==38&&o[37]==39&&o[38]==40&&o[39]==41),"an order saved with 28 screens (v1.19) keeps its arrangement, 내 차 to 레트로 9종 after it");}
        check(ClusterPicker.NAMES[ClusterPicker.OVERVIEW].equals("전체 조망")&&ClusterPicker.NAMES[ClusterPicker.GAUGES].equals("게이지")&&ClusterPicker.NAMES[ClusterPicker.GRAPHS].equals("그래프"),"overview, gauges, graphs first");
        check(ClusterPicker.NAMES[ClusterPicker.F1].equals("F1")&&ClusterPicker.NAMES[ClusterPicker.CLASSIC].equals("클래식"),"then F1, the symmetric pages, the drawn layouts");
        check(ClusterPicker.page(ClusterPicker.F1+1)==1&&ClusterPicker.page(ClusterPicker.CLASSIC)==5&&ClusterPicker.page(ClusterPicker.MANUAL-1)==19&&ClusterPicker.page(ClusterPicker.MANUAL)==20&&ClusterPicker.page(ClusterPicker.ECO)==21&&ClusterPicker.page(ClusterPicker.TACHO)==22,"screen after F1 maps to its PitRenderer page (서킷 19, 수동 20)");
        for(int i=0;i<ClusterPicker.SLOTS;i++){
            float x=ClusterPicker.left(i)+10,y=ClusterPicker.top(i)+10;
            check(ClusterPicker.hit(x,y)==i,"tile "+i+" hits itself");
        }
        check(ClusterPicker.SLOTS>=ClusterPicker.LISTED,"a tile for every screen (31 is none)");
        check(ClusterPicker.hit(ClusterPicker.left(1)-2,ClusterPicker.top(1)+10)==-1,"gap between tiles is no tile");
        check(ClusterPicker.hit(400,30)==-1,"header is outside the list");
        int last=ClusterPicker.SLOTS-1;
        check(ClusterPicker.top(last)+ClusterPicker.TILE_H<=480&&ClusterPicker.left(last)+ClusterPicker.TILE_W<=800,"last tile on screen");

        long none=0;
        check(ClusterPicker.next(0,none)==1&&ClusterPicker.next(ClusterPicker.COUNT-1,none)==0,"tap steps on and wraps");
        check(ClusterPicker.prev(1,none)==0&&ClusterPicker.prev(0,none)==ClusterPicker.COUNT-1,"swipe-back steps back and wraps");
        long hidden=(1L<<1)|(1L<<2)|(1L<<(ClusterPicker.COUNT-1));
        check(ClusterPicker.next(0,hidden)==3,"stepping skips hidden screens");
        {int[] o=ClusterPicker.naturalOrder();check(ClusterPicker.swipe(o,27,none,true)==30&&ClusterPicker.swipe(o,30,none,false)==27&&ClusterPicker.swipe(o,26,none,true)==27,"a swipe passes 내 차 and 네온 드라이브");}
        check((P==1?ClusterPicker.next(40,hidden)==0&&ClusterPicker.next(39,hidden)==40&&ClusterPicker.next(38,hidden)==39&&ClusterPicker.next(37,hidden)==38&&ClusterPicker.next(36,hidden)==37&&ClusterPicker.next(34,hidden)==36&&ClusterPicker.next(30,hidden)==32:ClusterPicker.next(32,hidden)==0&&ClusterPicker.next(30,hidden)==0),"and wraps past a hidden last screen (31 is none here)");
        check(ClusterPicker.shown(2,hidden)==3&&ClusterPicker.shown(4,hidden)==4,"a hidden saved screen opens the next shown one");
        check(ClusterPicker.toggle(none,6)==(1L<<6)&&ClusterPicker.toggle(1L<<6,6)==0,"toggle hides and shows");
        long allButOne=((1L<<ClusterPicker.COUNT)-1)&~(1L<<9)&~(1L<<31)&~(1L<<35);   // every screen but one hidden
        check(ClusterPicker.toggle(allButOne,9)==allButOne,"the last shown screen cannot be hidden");
        check(ClusterPicker.next(9,allButOne)==9,"one shown screen: a tap stays on it");

        int[] list=ClusterPicker.slots(hidden,false);
        check(list.length==ClusterPicker.LISTED-3&&list[0]==0&&list[1]==3&&list[list.length-1]==(P==1?40:30),"list shows only the shown screens, in order");
        check(ClusterPicker.slots(hidden,true).length==ClusterPicker.LISTED,"edit mode shows every screen");
        for(int s:ClusterPicker.slots(0,true))check(s!=31&&s!=35,"no list holds 31 nor 35");
        check(ClusterPicker.nth(0)==0&&ClusterPicker.nth(30)==30&&ClusterPicker.nth(31)==32&&(P==0?ClusterPicker.nth(32)==-1:ClusterPicker.nth(32)==33&&ClusterPicker.nth(33)==34&&ClusterPicker.nth(34)==36&&ClusterPicker.nth(35)==37&&ClusterPicker.nth(36)==38&&ClusterPicker.nth(37)==39&&ClusterPicker.nth(38)==40&&ClusterPicker.nth(39)==41&&ClusterPicker.nth(40)==-1)&&ClusterPicker.nth(-1)==-1,"the drive-mode choices skip 31 and 35");
        check(ClusterPicker.naturalOrder().length==32+8*P&&ClusterPicker.naturalOrder()[31]==32&&(P==0||ClusterPicker.naturalOrder()[32]==33&&ClusterPicker.naturalOrder()[33]==34&&ClusterPicker.naturalOrder()[34]==36&&ClusterPicker.naturalOrder()[35]==37&&ClusterPicker.naturalOrder()[36]==38&&ClusterPicker.naturalOrder()[37]==39&&ClusterPicker.naturalOrder()[38]==40&&ClusterPicker.naturalOrder()[39]==41),"natural order: 0-30, 32, 33");
        {long h=(1L<<32)|(1L<<5);check(ClusterPicker.mask(ClusterPicker.maskLo(h),ClusterPicker.maskHi(h))==h&&ClusterPicker.maskHi(h)==1,"레트로 9종's bit saved in the second int");}
        check(ClusterPicker.valid(-1)==0&&ClusterPicker.valid((1L<<ClusterPicker.COUNT)-1)==0&&ClusterPicker.valid(((1L<<ClusterPicker.COUNT)-1)&~(1L<<31))==0&&ClusterPicker.valid(hidden)==hidden&&ClusterPicker.valid(1L<<32)==(1L<<32)&&ClusterPicker.valid(1L<<30)==(1L<<30)&&ClusterPicker.valid(1L<<31)==0&&ClusterPicker.valid((1L<<31)|(1L<<4))==(1L<<4)&&ClusterPicker.valid(1L<<33)==(P==1?1L<<33:0)&&ClusterPicker.valid(1L<<34)==(P==1?1L<<34:0)&&ClusterPicker.valid(1L<<35)==0&&ClusterPicker.valid(1L<<36)==(P==1?1L<<36:0)&&ClusterPicker.valid(1L<<37)==(P==1?1L<<37:0)&&ClusterPicker.valid(1L<<38)==(P==1?1L<<38:0)&&ClusterPicker.valid(1L<<39)==(P==1?1L<<39:0)&&ClusterPicker.valid(1L<<40)==(P==1?1L<<40:0)&&ClusterPicker.valid(1L<<41)==(P==1?1L<<41:0)&&ClusterPicker.valid(1L<<42)==0,"hiding every screen shows everything; 30, 32 and 33 can be hidden; a test build's WRC bit (31) and 커스텀 화면's (35) are dropped; a bit past the last screen resets");
        // Mode screen, defaults: SPORT -> F1, ECO -> 원래 화면 (stay), NORMAL -> 원래 화면 (stay).
        int[] def=ClusterPicker.MODE_DEFAULT;
        check(def[2]==ClusterPicker.F1&&def[0]==-1&&def[1]==-1&&"SPORT".equals(ClusterPicker.MODE_NAMES[2]),"default mode screens: SPORT opens F1, the rest stay");
        check(ClusterPicker.modeSlot(3)==0&&ClusterPicker.modeSlot(0)==1&&ClusterPicker.modeSlot(1)==2&&ClusterPicker.modeSlot(2)==-1,"mode slots: ECO · NORMAL · SPORT, the 테마 bar's order");
        check(ClusterPicker.validTarget(-1)==-1&&ClusterPicker.validTarget(ClusterPicker.COUNT)==-1&&ClusterPicker.validTarget(4)==4,"saved targets checked");
        int[] st=ClusterPicker.onMode(-1,1,5,-1,0,def);check(st[0]==5,"first known mode moves nothing");
        st=ClusterPicker.onMode(0,1,5,-1,0,def);check(st[0]==ClusterPicker.F1&&st[1]==5,"SPORT opens F1, remembers the screen");
        st=ClusterPicker.onMode(1,0,st[0],st[1],0,def);check(st[0]==5&&st[1]==-1,"SPORT -> NORMAL returns to the remembered screen");
        st=ClusterPicker.onMode(0,3,5,-1,0,def);check(st[0]==5&&st[1]==-1,"ECO has no default screen: it stays put");
        st=ClusterPicker.onMode(0,1,5,-1,1L<<ClusterPicker.F1,def);check(st[0]==5&&st[1]==-1,"hidden F1: SPORT stays put");
        st=ClusterPicker.onMode(1,1,3,5,0,def);check(st[0]==3&&st[1]==5,"same mode: nothing");
        st=ClusterPicker.onMode(1,-1,3,5,0,def);check(st[0]==3&&st[1]==5,"mode lost: nothing");
        // Customised: SPORT -> race (F1+2), ECO -> a chosen screen, NORMAL -> overview.
        int race=ClusterPicker.F1+2;int[] mine={ClusterPicker.GAUGES,ClusterPicker.OVERVIEW,race};   // ECO · NORMAL · SPORT
        st=ClusterPicker.onMode(0,1,9,-1,0,mine);check(st[0]==race&&st[1]==9,"SPORT opens the chosen screen");
        st=ClusterPicker.onMode(1,3,st[0],st[1],0,mine);check(st[0]==ClusterPicker.GAUGES&&st[1]==9,"ECO opens its chosen screen, keeps the return");
        st=ClusterPicker.onMode(3,0,st[0],st[1],0,mine);check(st[0]==ClusterPicker.OVERVIEW,"NORMAL opens its chosen screen");
        st=ClusterPicker.onMode(0,1,4,-1,0,new int[]{-1,-1,ClusterPicker.COUNT+3});check(st[0]==4,"a bad saved target moves nothing");
        {int[] ok=ClusterPicker.defaultOrder();check(ClusterPicker.validOrder(ok)==ok,"a whole order comes back as it is, uncopied (the header asks on every frame)");}
        {int[] o=ClusterPicker.validOrder(null);int a=o[0],b=o[1],c=o[2],d=o[3];
            int[] m=ClusterPicker.move(o.clone(),0,2);check(m[0]==b&&m[1]==c&&m[2]==a&&m[3]==d,"move: the first screen dropped at position 2");
            m=ClusterPicker.move(o.clone(),3,0);check(m[0]==d&&m[1]==a&&m[2]==b&&m[3]==c,"move: position 3 dropped at the top");
            m=ClusterPicker.move(o.clone(),2,2);check(java.util.Arrays.equals(m,o),"move: same place keeps the order");
            m=ClusterPicker.move(o.clone(),0,o.length+5);check(java.util.Arrays.equals(m,o),"move: out of range keeps the order");}
        {int[] d=ClusterPicker.defaultOrder();boolean[] seen=new boolean[ClusterPicker.COUNT];boolean perm=d.length==ClusterPicker.LISTED;
         for(int s:d){perm&=ClusterPicker.has(s)&&!seen[s];if(perm)seen[s]=true;}
         check(perm,"default order lists every screen once (no 31)");
         {int t=-1;for(int i=0;i<d.length;i++)if(d[i]==12)t=i;check(t>0&&d[t-1]==9&&d[t+1]==ClusterPicker.RETRO8,"default order: 레트로 9종 after 80년대, as the test build");}
         check(java.util.Arrays.equals(ClusterPicker.validOrder(null),d),"no saved order: the default");
         int n=d.length;check(d[0]==ClusterPicker.OVERVIEW&&d[n-1-6*P]==ClusterPicker.CAR3D&&d[n-2-6*P]==ClusterPicker.NEON_DRIVE&&d[n-3-6*P]==15&&(P==0||d[n-6]==ClusterPicker.MUSIC&&d[n-5]==ClusterPicker.TRAIN&&d[n-4]==ClusterPicker.APEX&&d[n-3]==ClusterPicker.NAMP&&d[n-2]==ClusterPicker.TRIPLE&&d[n-1]==ClusterPicker.CARAUDIO),"overview first; 아케이드, 네온 드라이브, 내 차 (screens you go into) last, then 음악 (added 12-09), 파워트레인 (12-11), N앰프 (12-22), 트리플 게이지 (12-23), 카오디오 (12-25)");}
        check(ClusterPicker.MAINT==30&&ClusterPicker.NAMES[ClusterPicker.MAINT].equals("정비")&&ClusterPicker.ORDER_VERSION==4,"정비 30, order version 4 (as the test build)");
        {int[] d=ClusterPicker.defaultOrder();int t=-1;for(int i=0;i<d.length;i++)if(d[i]==11)t=i;check(t>=0&&d[t+1]==ClusterPicker.MAINT,"default order: 정비 right after 택시");}
        {int[] saved=new int[30];for(int i=0;i<30;i++)saved[i]=29-i;   // a v1.20 (v3) order, reversed: 11 at index 18
         int[] o=ClusterPicker.validOrder(ClusterPicker.migrateOrder4(saved));
         check(o.length==32+8*P&&o[0]==29&&o[18]==11&&o[19]==ClusterPicker.MAINT&&o[30]==0&&o[31]==ClusterPicker.RETRO8&&(P==0||o[32]==ClusterPicker.POWER&&o[33]==ClusterPicker.MUSIC&&o[34]==ClusterPicker.TRAIN&&o[35]==ClusterPicker.APEX&&o[36]==ClusterPicker.BOOST),"v3 order kept, 정비 inserted after 택시 ("+java.util.Arrays.toString(o)+")");
         int[] q=ClusterPicker.migrateOrder4(new int[]{0,1,2});check(q[q.length-1]==ClusterPicker.MAINT,"no 택시 in the saved order: 정비 at the end");}
        // A test build's WRC (30 in its v3 numbers, 31 in v4): this build has none, the rest of a test build's order stays.
        {int[] t3=new int[31];for(int i=0;i<31;i++)t3[i]=30-i;   // a test build's v3 order with WRC 30 first
         int[] o=ClusterPicker.validOrder(ClusterPicker.migrateOrder4(t3));
         check(o.length==32+8*P&&o[0]==29&&o[19]==ClusterPicker.MAINT&&o[30]==0&&o[31]==ClusterPicker.RETRO8&&(P==0||o[32]==ClusterPicker.POWER&&o[33]==ClusterPicker.MUSIC&&o[34]==ClusterPicker.TRAIN&&o[35]==ClusterPicker.APEX&&o[36]==ClusterPicker.BOOST),"a test v3 order: WRC goes, 정비 after 택시 ("+java.util.Arrays.toString(o)+")");
         check(ClusterPicker.renumber4(30)==31&&!ClusterPicker.has(31)&&ClusterPicker.validTarget(31)==-1,"a test build's WRC screen is none here");
         check(ClusterPicker.valid(ClusterPicker.renumberMask4((1L<<30)|(1L<<2)))==(1L<<2),"a hidden test WRC bit is dropped, the rest kept");}
        {int[] t4=new int[33];for(int i=0;i<33;i++)t4[i]=32-i;int[] o=ClusterPicker.validOrder(t4);   // a test build's order, 레트로 9종 then WRC first
         check(o.length==32+8*P&&o[0]==32&&o[1]==30&&o[31]==0&&(P==0||o[32]==ClusterPicker.POWER&&o[33]==ClusterPicker.MUSIC&&o[34]==ClusterPicker.TRAIN&&o[35]==ClusterPicker.APEX&&o[36]==ClusterPicker.BOOST),"a test v4 order keeps its arrangement without WRC");
         int[] s=ClusterPicker.saved(o);check(s.length==33+8*P&&s[32+8*P]==31&&java.util.Arrays.equals(ClusterPicker.validOrder(s),o),"saved with WRC at the end, read back the same");}
        // 커스텀 화면 (35) removed the same day it came (12-11): a saved order, mask, favourites count or screen with it reads as if it never was
        if(P==1){int[] d=ClusterPicker.defaultOrder();int[] w=new int[d.length+1];w[0]=35;System.arraycopy(d,0,w,1,d.length);
         check(java.util.Arrays.equals(ClusterPicker.validOrder(w),d),"a saved order with 35 (first) reads as the order without it");
         check(ClusterPicker.favOf(w,7)==6,"35 above the favourites line was no favourite");
         check(ClusterPicker.valid((1L<<35)|(1L<<2))==(1L<<2)&&ClusterPicker.valid(1L<<35)==0,"a hidden 35 bit is dropped, the rest kept");
         check(ClusterPicker.ALL==(((1L<<ClusterPicker.COUNT)-1)&~(1L<<31)&~(1L<<35)),"no bit for 31 nor 35");}
        // The favourites line (2026-11-28): the screens above it are the header strip, the rest only the list.
        {int[] d=ClusterPicker.defaultOrder();int N=ClusterPicker.LISTED,LINE=ClusterPicker.LINE;
         int[] rows=ClusterPicker.rows(d,0L,7);
         check(rows.length==N+2&&rows[7]==LINE&&rows[0]==d[0]&&rows[6]==d[6]&&rows[8]==d[7]&&rows[N]==d[N-1]&&rows[N+1]==ClusterPicker.OFF,"the line is a row of its own after the 7th screen, the 미사용 line last when every screen is on");
         check(ClusterPicker.favOf(rows)==7&&java.util.Arrays.equals(ClusterPicker.orderOf(rows),d),"rows give the order and the line's place back");
         int[] bar=ClusterPicker.bar(d,0,7);check(bar.length==7&&bar[0]==d[0]&&bar[6]==d[6],"the strip = the screens above the line, in order");
         bar=ClusterPicker.bar(d,1L<<d[1],7);check(bar.length==6&&bar[1]==d[2],"a screen switched off leaves the strip (no other takes its place)");
         int[] tabs=ClusterPicker.tabs(d,0,7,d[20]);check(tabs.length==8&&tabs[7]==d[20],"the current screen from below the line rides at the strip's end");
         check(ClusterPicker.tabs(d,0,7,d[3]).length==7,"a favourite on show adds no tab");
         check(ClusterPicker.starred(d,7,d[6])&&!ClusterPicker.starred(d,7,d[7]),"starred = above the line");
         int[] r=ClusterPicker.moveRow(d,0L,7,21,0);   // 맨 위로 from below the line (row 21 = the 21st screen: the line is row 7)
         check(ClusterPicker.orderOf(r)[0]==d[20]&&ClusterPicker.orderOf(r)[1]==d[0]&&ClusterPicker.favOf(r)==8,"to the top from below: one more favourite, the others keep their order");
         r=ClusterPicker.moveRow(d,0L,7,2,10);check(ClusterPicker.favOf(r)==6&&ClusterPicker.orderOf(r)[9]==d[2],"a favourite dragged below the line: one fewer");
         r=ClusterPicker.moveRow(d,0L,7,7,3);check(ClusterPicker.favOf(r)==3&&java.util.Arrays.equals(ClusterPicker.orderOf(r),d),"the line itself moves: the count changes, the order does not");
         r=ClusterPicker.moveRow(d,0L,7,7,0);check(ClusterPicker.favOf(r)==1,"the line stops under the first row (at least one favourite)");
         r=ClusterPicker.moveRow(d,0L,1,0,5);check(ClusterPicker.favOf(r)==1&&ClusterPicker.orderOf(r)[0]!=d[0],"the last favourite dragged out: the next screen takes its place");
         r=ClusterPicker.moveRow(d,0L,7,8,7);check(ClusterPicker.favOf(r)==8&&java.util.Arrays.equals(ClusterPicker.orderOf(r),d),"▲ on the first row below the line crosses it");
         // 미사용 (2026-11-28): the screens switched off sit under a second line at the bottom of the list
         long offs=(1L<<d[2])|(1L<<d[10]);int OFF=ClusterPicker.OFF;
         rows=ClusterPicker.rows(d,offs,7);int oi=N-1;   // N-2 shown + the favourites line above the 미사용 line
         check(rows.length==N+2&&rows[oi]==OFF&&rows[oi+1]==d[2]&&rows[oi+2]==d[10],"switched-off screens under the 미사용 line, in their order");
         check(ClusterPicker.favOf(rows)==6&&rows[0]==d[0]&&rows[2]==d[3],"a favourite switched off leaves the favourites (6 left above the line)");
         check(ClusterPicker.hiddenOf(rows)==offs,"rows give the switched-off set back");
         check(java.util.Arrays.equals(ClusterPicker.bar(ClusterPicker.orderOf(rows),ClusterPicker.hiddenOf(rows),ClusterPicker.favOf(rows)),ClusterPicker.bar(d,offs,7)),"the strip is the same before and after the list is sorted this way");
         r=ClusterPicker.moveRow(d,0L,7,3,N+1);check(ClusterPicker.hiddenOf(r)==(1L<<d[3])&&r[N]==OFF&&r[N+1]==d[3]&&ClusterPicker.favOf(r)==6,"사용 → 미사용: the row moves right under the 미사용 line");
         r=ClusterPicker.moveRow(d,offs,7,oi+2,oi);check(ClusterPicker.hiddenOf(r)==(1L<<d[2])&&r[oi]==d[10]&&r[oi+1]==OFF,"미사용 → 사용: the row moves to the end of the screens in use");
         r=ClusterPicker.moveRow(d,offs,7,oi+1,0);check(r[0]==d[2]&&ClusterPicker.hiddenOf(r)==(1L<<d[10])&&ClusterPicker.favOf(r)==7,"맨 위로 from 미사용: on again, a favourite");
         r=ClusterPicker.moveRow(d,offs,7,oi,2);check(java.util.Arrays.equals(r,rows),"the 미사용 line itself does not move");
         r=ClusterPicker.moveRow(d,offs,7,6,oi+2);check(r[oi-1]==LINE&&r[oi]==OFF&&ClusterPicker.favOf(r)==oi-1,"the favourites line dragged below the 미사용 line stops just above it");
         long all=ClusterPicker.ALL&~(1L<<d[0]);rows=ClusterPicker.rows(d,all,7);
         check(rows[0]==d[0]&&rows[1]==LINE&&rows[2]==OFF,"one screen in use: it, the favourites line, the 미사용 line");
         r=ClusterPicker.moveRow(d,all,7,0,5);check(java.util.Arrays.equals(r,rows),"the last screen in use cannot go under the 미사용 line");
         check(ClusterPicker.validFav(0)==1&&ClusterPicker.validFav(99)==N&&ClusterPicker.validFav(7)==7&&ClusterPicker.FAV_DEFAULT==7,"the saved count: 1 to every screen, 7 by default");
         int[] g=ClusterPicker.grid(d,0);int M=ClusterPicker.MAINT,C3=ClusterPicker.CAR3D,ND=ClusterPicker.NEON_DRIVE;
         int O=P==1?36:30;   // 부스트 (12-15) made 31 dashboards: the own row moved to the 7th row (SLOTS 42)
         check(g.length==ClusterPicker.SLOTS&&g[0]==d[0]&&g[28+2*P]>=0&&(P==1||g[29]==-1)&&(P==0||g[31]==ClusterPicker.NAMP&&g[32]==ClusterPicker.TRIPLE&&g[33]==ClusterPicker.CARAUDIO&&g[34]==-1)&&g[O]==M&&g[O+1]==ND&&g[O+2]==C3&&g[O+3]==(P==1?ClusterPicker.MUSIC:-1)&&g[O+4]==(P==1?ClusterPicker.TRAIN:-1)&&g[O+5]==(P==1?ClusterPicker.APEX:-1),"the list: 34 dashboards (출력·토크 · 부스트 · N앰프 · 트리플 게이지 · 카오디오, no WRC here), then 정비 · 네온 드라이브 · 내 차 · 음악 · 파워트레인 · N 에이펙스 on a row of their own");
         for(int i=0;i<29+2*P;i++)check(g[i]!=M&&g[i]!=C3&&g[i]!=ND,"no tool or 3D screen among the dashboards (slot "+i+")");
         long hid=1L<<d[0];g=ClusterPicker.grid(d,hid);check(g[0]==d[1]&&g[27+2*P]>=0&&(P==1||g[28]==-1)&&g[O]==M,"a screen switched off is not in the list");
         g=ClusterPicker.grid(d,1L<<ClusterPicker.RETRO8);for(int x:g)check(x!=ClusterPicker.RETRO8,"screen 32 switched off (a bit an int mask did not have) is not in the list");
         check(ClusterPicker.bar(d,1L<<ClusterPicker.RETRO8,N).length==N-1&&ClusterPicker.bar(d,1L,N).length==N-1,"the strip tells screen 32 from screen 0");
         long few=-1L;for(int i=0;i<10;i++)few&=~(1L<<d[i]);few&=~(1L<<C3);g=ClusterPicker.grid(d,few);   // ten shown (d[0..9] holds 정비) and 내 차
         check(g[8]>=0&&g[9]==-1&&g[12]==M&&g[13]==C3&&g[14]==-1,"few screens: the own row comes right under the dashboards ("+g[9]+","+g[12]+","+g[13]+")");
         check(ClusterPicker.defaultFav(d,0)==7,"nothing saved: the line after the 7th screen");
         {long on=-1L;for(int i:new int[]{3,9,12,20,25})on&=~(1L<<d[i]);   // an owner who kept five screens, spread over the order
          check(ClusterPicker.defaultFav(d,on)==26&&ClusterPicker.bar(d,on,ClusterPicker.defaultFav(d,on)).length==5,"fewer than 7 switched on: all of them stay on the strip, the line right under the last (row 26)");
          long off=(1L<<d[0])|(1L<<d[4]);check(ClusterPicker.defaultFav(d,off)==9&&ClusterPicker.bar(d,off,9).length==7,"switched-off screens do not use up the 7");}
         check(ClusterPicker.own(M)&&ClusterPicker.own(C3)&&ClusterPicker.own(ND)&&!ClusterPicker.own(31),"own kind: 정비, 내 차, 네온 드라이브");        // A test build's saved favourites count with its WRC above the line (WRC is no favourite here), and the way back.
        {int[] t=ClusterPicker.defaultOrder();int[] ts=new int[t.length+1];ts[0]=t[0];ts[1]=t[1];ts[2]=31;System.arraycopy(t,2,ts,3,t.length-2);
         int[] o=ClusterPicker.validOrder(ts);int f=ClusterPicker.favOf(ts,7);
         check(f==6&&java.util.Arrays.equals(ClusterPicker.bar(o,0,f),java.util.Arrays.copyOf(t,6)),"a test order with WRC 3rd and 7 favourites: the other 6 are the strip here");
         check(ClusterPicker.favOf(ts,2)==2&&ClusterPicker.favOf(ClusterPicker.saved(o),7)==7&&ClusterPicker.favOf(null,40)==N,"WRC below the line, or saved by this build (WRC last): the count as saved");
         int[] rw=ClusterPicker.rows(o,0L,f);check(rw.length==N+2&&ClusterPicker.orderOf(rw).length==N,"rows of an order without WRC");
         for(int s:rw)check(s!=31,"no WRC row");
         check(ClusterPicker.tabs(o,0,f,31).length==6,"a test build's WRC as the current screen adds no tab");}}
        // A screen an update brings joins the end of the favourites once (upstream 447e5fe1).
        {int[] o=ClusterPicker.defaultOrder();long known=ClusterPicker.ALL&~(1L<<ClusterPicker.BOOST);
         int f=ClusterPicker.joinNew(o,0,7,known);
         check(f==8&&o[7]==ClusterPicker.BOOST&&ClusterPicker.tabs(o,0,f,-1)[7]==ClusterPicker.BOOST,"부스트 new: the 8th favourite, a tab");
         check(java.util.Arrays.equals(java.util.Arrays.copyOf(o,7),java.util.Arrays.copyOf(ClusterPicker.defaultOrder(),7))&&ClusterPicker.validOrder(o)==o,"the favourites before it stay, the order stays whole");
         int[] o2=ClusterPicker.defaultOrder();check(ClusterPicker.joinNew(o2,0,7,ClusterPicker.ALL)==7&&java.util.Arrays.equals(o2,ClusterPicker.defaultOrder()),"nothing new: nothing moves");
         int[] o3=ClusterPicker.defaultOrder();check(ClusterPicker.joinNew(o3,1L<<ClusterPicker.BOOST,7,known)==7&&java.util.Arrays.equals(o3,ClusterPicker.defaultOrder()),"a switched-off new screen stays");
         int[] o4=ClusterPicker.defaultOrder();check(ClusterPicker.joinNew(o4,0,7,ClusterPicker.ALL&~(1L<<o4[2]))==7,"a new screen already a favourite stays");
         int[] o5=ClusterPicker.validOrder(java.util.Arrays.copyOf(ClusterPicker.defaultOrder(),ClusterPicker.LISTED-1));   // the order saved by the build before 카오디오 (41)
         if(P==1)check(ClusterPicker.TRIPLE==40&&ClusterPicker.NAMES[40].equals("트리플 게이지")&&ClusterPicker.CARAUDIO==41&&ClusterPicker.NAMES[41].equals("카오디오")&&!ClusterPicker.own(41)&&o5[o5.length-1]==41&&ClusterPicker.joinNew(o5,0,7,ClusterPicker.ALL&~(1L<<41))==8&&o5[7]==41&&o5[6]==ClusterPicker.defaultOrder()[6],"카오디오: after a saved order, then the last tab once");}
        // N앰프, 트리플 게이지 and 카오디오 for an install without cluster_known (v1.35.8 and older; owner 12-24): its order names 0..38 only.
        if(P==1){int NA=ClusterPicker.NAMP,TR=ClusterPicker.TRIPLE,CA=ClusterPicker.CARAUDIO,n=0;int[] full=ClusterPicker.defaultOrder(),old=new int[ClusterPicker.LISTED-3];
         for(int i=full.length-1;i>=0;i--)if(full[i]<NA)old[n++]=full[i];   // an owner's own order
         check(n==old.length,"v1.35.8 had every screen but the three");
         check((ClusterPicker.ALL&~ClusterPicker.known(null,old))==((1L<<NA)|(1L<<TR)|(1L<<CA)),"no record: just the three are new");
         check(ClusterPicker.joinNew(ClusterPicker.validOrder(old),0,5,ClusterPicker.ALL)==5,"(what it did before: counted as known, no tab)");
         long off=1L<<old[1];int[] o=ClusterPicker.validOrder(old);int f=ClusterPicker.joinNew(o,off,5,ClusterPicker.known(null,old));int[] tabs=ClusterPicker.tabs(o,off,f,-1);
         check(f==8&&tabs.length==7&&tabs[4]==NA&&tabs[5]==TR&&tabs[6]==CA,"the three at the end of the tabs, the switched-off one still off");
         check(java.util.Arrays.equals(java.util.Arrays.copyOf(o,5),java.util.Arrays.copyOf(old,5))&&java.util.Arrays.equals(java.util.Arrays.copyOfRange(o,8,o.length),java.util.Arrays.copyOfRange(old,5,old.length)),"the owner's order stays, above and below the line");
         int[] again=o.clone();check(ClusterPicker.joinNew(again,off,f,ClusterPicker.known(ClusterPicker.ALL,o))==f&&java.util.Arrays.equals(again,o),"the next start: nothing joins twice");
         int[] down=new int[o.length];int k=0;for(int s:o)if(s!=TR)down[k++]=s;down[k]=TR;   // the owner takes 트리플 게이지 off the tabs
         check(ClusterPicker.joinNew(down,off,7,ClusterPicker.known(ClusterPicker.ALL,down))==7&&ClusterPicker.joinNew(down,off,7,ClusterPicker.known(null,down))==7,"taken off the tabs: no update brings it back");
         check(ClusterPicker.joinNew(o.clone(),off|(1L<<NA),f,ClusterPicker.known(null,o))==f,"switched off: stays off");
         int[] r=ClusterPicker.validOrder(old);check(ClusterPicker.joinNew(r,0,5,ClusterPicker.known(ClusterPicker.ALL,old))==8,"old settings put back into this build: they join as in an update");
         check(ClusterPicker.known(null,null)==ClusterPicker.ALL,"no order saved: the default order has them, nothing joins");}
        groups();
        System.out.println("PASS "+checks+" cluster picker checks");
    }
    /** 묶음 (owner 12-25): every screen in one group of at most six, so no row runs over; rows close up over what is switched off. */
    private static void groups(){
        final int G=ClusterPicker.GROUP_NAMES.length,C=ClusterPicker.COLS;int[] o=ClusterPicker.defaultOrder(),in=new int[G];
        check(G*C==ClusterPicker.SLOTS&&ClusterPicker.groupSizes().length==G,"a row a group");
        for(int k=0;k<G;k++)check(ClusterPicker.groupSizes()[k]<=C,ClusterPicker.GROUP_NAMES[k]+" has "+ClusterPicker.groupSizes()[k]+" screens: a row holds "+C);
        for(int s=0;s<ClusterPicker.COUNT;s++)if(ClusterPicker.has(s))check(ClusterPicker.groupsWith(s)==1,"screen "+s+" "+ClusterPicker.NAMES[s]+" is in "+ClusterPicker.groupsWith(s)+" groups: ClusterPicker.GROUPS needs it once");
        long[] offs={0,ClusterPicker.ALL&~keep(0,8,26,25,3,1,22,34,32,28),ClusterPicker.ALL&~keep(22),keep(34,20,39),keep(8)};   // all · ten on · one on · 음악 off · 클래식 off
        for(long off:offs){int[] g=ClusterPicker.grid(o,off,true);int n=0;boolean end=false;int last=-1;
            for(int r=0;r<G;r++){int k=-1;boolean gap=false;
                for(int c=0;c<C;c++){int s=g[r*C+c];if(s<0){gap=true;continue;}
                    n++;check(!gap&&!end,"no hole in a row, no empty row above another");check((off&(1L<<s))==0,"nothing switched off: "+s);
                    if(k<0)k=ClusterPicker.groupOf(s);check(ClusterPicker.groupOf(s)==k&&k>last,"one group a row, the groups in their order");
                    if(c>0)check(at(o,g[r*C+c-1])<at(o,s),"a group keeps the saved order");
                    float x=ClusterPicker.left(r*C+c,true),y=ClusterPicker.top(r*C+c);check(ClusterPicker.hit(x+1,y+1,true)==r*C+c&&ClusterPicker.hit(x+ClusterPicker.G_W-1,y+ClusterPicker.TILE_H-1,true)==r*C+c&&x+ClusterPicker.G_W<=800,"tile hits itself");}
                if(k<0)end=true;else last=k;}
            check(n==ClusterPicker.slots(o,off,false).length,"every screen that is on: "+n);
            check(java.util.Arrays.equals(ClusterPicker.grid(o,off,false),ClusterPicker.grid(o,off)),"내 순서 is the list as it was");}
        int[] one=ClusterPicker.grid(o,offs[2],true);check(one[0]==22&&one[1]<0&&one[C]<0,"one on: one row, one tile");
        int[] r=o.clone(),b=ClusterPicker.grid(o,0,true);r[at(o,0)]=26;r[at(o,26)]=0;int[] g=ClusterPicker.grid(r,0,true);check(g[0]==26&&b[0]==0,"the user's order inside a group");
        for(int i=0;i<ClusterPicker.SLOTS;i++)check(ClusterPicker.hit(ClusterPicker.G_NAME_L+20,ClusterPicker.top(i)+20,true)==-1,"a group's name is no tile");
        check(!ClusterPicker.groupsAtStart(true)&&ClusterPicker.groupsAtStart(false),"묶음 on a new install only");
        check(HeaderTabs.view(HeaderTabs.viewL(0)+5,20)==0&&HeaderTabs.view(HeaderTabs.viewL(1)+5,20)==1&&HeaderTabs.view(HeaderTabs.LIST_L+1,20)==-1&&HeaderTabs.view(HeaderTabs.viewL(0)-1,20)==-1&&HeaderTabs.view(HeaderTabs.viewL(0)+5,61)==-1,"묶음 | 내 순서: its halves, not ☷, not a tile");
    }
    /** A car without a 3D model of its own (CarModel.model3d, owner 12-25): 내 차 is on no list, strip, swipe or drive mode, and what is saved keeps it. */
    private static void noModel(){
        final int C3=ClusterPicker.CAR3D,L=ClusterPicker.LISTED;int[] o=ClusterPicker.defaultOrder();
        for(String p:new String[]{"pd_kr","js_kr","jsn_kr"}){com.veloster.vehicle.CarModel.use(p);
            check(ClusterPicker.missing()==0&&ClusterPicker.listed()==L&&at(ClusterPicker.grid(o,0),C3)>=0&&ClusterPicker.shown(o,C3,0)==C3&&ClusterPicker.rows(o,0,7).length==L+2,p+": 내 차 as before");}
        try{for(String p:new String[]{"ad_kr","adpe_kr","lffl_kr","ig_kr","os_kr","os19_kr","tlfl_kr","qx_kr","tm_kr","ig19_kr","vf_kr","vfsd_kr","nc18_kr","lfflhev_kr","lfflphev_kr","aehev_kr","aephev_kr","ighev_kr","ighev19_kr","K88",""}){com.veloster.vehicle.CarModel.use(p);
            int[] f=ClusterPicker.move(o,at(o,C3),2),r=ClusterPicker.rows(f,0,5);   // 내 차 a favourite, third
            check(ClusterPicker.listed()==L-1&&r.length==L+1&&at(r,C3)<0&&ClusterPicker.favOf(r)==4,p+": not in the settings' list, the line under the other four");
            check(at(ClusterPicker.grid(f,0),C3)<0&&at(ClusterPicker.grid(f,0,true),C3)<0&&at(ClusterPicker.bar(f,0,5),C3)<0&&at(ClusterPicker.tabs(f,0,5,C3),C3)<0,p+": on no list or strip");
            check(ClusterPicker.shown(f,C3,0)==f[3]&&ClusterPicker.next(f,f[1],0)==f[3]&&ClusterPicker.prev(f,f[3],0)==f[1],p+": saved on show, or turned past: the next one");
            check(ClusterPicker.shown(f,C3,ClusterPicker.ALL&~(1L<<C3))==0,p+": the only one left on: 전체 조망");
            check(ClusterPicker.onMode(0,1,8,-1,0,new int[]{-1,-1,C3})[0]==8,p+": a drive mode set to it opens nothing");
            boolean in=false;for(int i=0;i<=ClusterPicker.listed();i++)in|=ClusterPicker.pick(i)==C3;check(!in&&ClusterPicker.pick(ClusterPicker.listed())==-1&&ClusterPicker.pick(0)==0,p+": no drive mode choice");
            check(java.util.Arrays.equals(ClusterPicker.orderOf(r,f),f)&&ClusterPicker.favOf(r,ClusterPicker.orderOf(r,f),f,5)==5,p+": nothing moved: the saved order and count");
            for(int fav=1;fav<=L;fav++)for(int from=0;from<r.length;from+=5)for(int to=0;to<r.length;to+=3){int[] m=ClusterPicker.moveRow(f,0,fav,from,to),n=ClusterPicker.orderOf(m,f);int nf=ClusterPicker.favOf(m,n,f,fav);
                check(java.util.Arrays.equals(ClusterPicker.validOrder(n.clone()),n)&&nf>=1&&nf<=L,p+": a moved row keeps a whole order");
                check(java.util.Arrays.equals(ClusterPicker.rows(n,ClusterPicker.hiddenOf(m),nf),m),p+": and reads back as moved "+fav+" "+from+" "+to);}
        }}finally{com.veloster.vehicle.CarModel.use("pd_kr");}
    }
    private static long keep(int... s){long m=0;for(int x:s)if(ClusterPicker.has(x))m|=1L<<x;return m;}
    private static int at(int[] o,int s){for(int i=0;i<o.length;i++)if(o[i]==s)return i;return -1;}
}
