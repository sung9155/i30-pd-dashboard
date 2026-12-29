import com.veloster.vehicle.HeaderClock;
import com.veloster.vehicle.HeaderTabs;

/** Header tab strip: dynamic shown-screen tabs, hit testing, clamped scrolling that keeps the current tab in view. */
public final class HeaderTabsTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        HeaderTabs h=new HeaderTabs();
        // three narrow tabs that fit: no scroll, each hit maps to its screen id
        h.setTabs(new int[]{0,3,5},new float[]{100,100,100},0);
        check(h.count()==3,"three shown tabs");
        check(h.x(0)==HeaderTabs.LEFT,"first tab starts at the strip's left edge");
        check(h.screenAt(h.hit(HeaderTabs.LEFT+10,20))==0,"left tab is screen 0");
        check(h.screenAt(h.hit(HeaderTabs.LEFT+110,20))==3,"second tab is screen 3");
        check(h.hit(40,20)==-1&&h.hit(700,20)==-1,"the clock and the buttons are outside the strip");
        check(h.hit(130,60)==-1,"below the header is not a tab");
        check(h.maxScroll()==0&&!h.moreRight()&&!h.moreLeft(),"tabs that fit do not scroll");
        // a sideways drag on the strip is a scroll, not a tap (and clamps at 0 when nothing overflows)
        h.down(300,20);check(!h.move(305,22),"small wobble is not a drag");check(!h.up(),"wobble stays a tap");
        h.down(300,20);h.move(260,20);check(h.scroll()==0&&h.up(),"a sideways drag on the strip is not a tap");
        h.down(300,200);check(!h.move(200,200)&&!h.up(),"a drag that starts in the body is not the strip's");
        // many wide tabs overflow: the strip scrolls and keeps the current tab in view
        int n=12;int[] ids=new int[n];float[] w=new float[n];for(int i=0;i<n;i++){ids[i]=i;w[i]=90;}
        h.setTabs(ids,w,n-1);
        check(h.maxScroll()>0&&h.moreLeft()&&h.current()==n-1,"overflow scrolls and the last tab is current");
        check(h.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"the current tab is scrolled fully into view");
        // the current tab is brought into view only when the current screen changes, so a drag can look past it
        h.setTabs(ids,w,0);check(h.scroll()==0,"a new current screen (first tab) scrolls back to it");
        h.down(500,20);h.move(300,20);h.up();h.setTabs(ids,w,0);
        check(h.scroll()==200,"next frame keeps the dragged position though the current tab is off-strip");
        h.setTabs(ids,w,n-1);check(h.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"switching screens snaps to its tab again");
        // a drag may start just below the tabs (above the body's swipe zone)
        h.setTabs(ids,w,0);h.down(400,50);check(h.move(380,50)&&h.scroll()==20&&h.up(),"a drag starting at y 50 scrolls the strip");
        check(HeaderTabs.GRAB<=52,"the grab zone ends where the body swipe begins (y > 52)");
        // a quick flick coasts on and stops; a slow drag released at rest does not
        h.setTabs(ids,w,0);h.down(500,20);h.move(480,20,1000);h.move(460,20,1016);h.move(440,20,1032);
        float s0=h.scroll();check(h.up(1040)&&h.flinging(),"a flick released while moving coasts");
        h.step(1100);check(h.scroll()>s0,"the coast keeps scrolling the same way");
        for(long t=1116;t<4000&&h.flinging();t+=16)h.step(t);
        check(!h.flinging()&&h.scroll()<=h.maxScroll(),"the coast stops, clamped");
        h.down(300,20);check(!h.flinging(),"touching stops a coast");
        h.move(250,20,5000);h.move(250,20,5300);check(h.up(5300)&&!h.flinging(),"a drag that ends at rest does not coast");
        {HeaderTabs t=new HeaderTabs();int[] a=new int[12];float[] aw=new float[12];for(int i=0;i<12;i++){a[i]=i;aw[i]=90;}
         t.setTabs(a,aw,0);   // screen 0 on show, first tab
         int[] b=new int[12];for(int i=0;i<11;i++)b[i]=i+1;b[11]=0;t.setTabs(b,aw,11);   // it left the favourites: now the last tab
         check(t.x(11)+aw[11]<=HeaderTabs.RIGHT+0.5f,"the same screen moved to the strip's end is brought into view");}
        {HeaderTabs t=new HeaderTabs();int[] a=new int[8];float[] ko=new float[8],en=new float[8];for(int i=0;i<8;i++){a[i]=i;ko[i]=60;en[i]=80;}
         t.setTabs(a,ko,7);check(t.x(7)+ko[7]<=HeaderTabs.RIGHT+0.5f,"korean labels: the last tab in view");
         t.setTabs(a,en,7);check(t.x(7)+en[7]<=HeaderTabs.RIGHT+0.5f,"same screen, wider (English) labels: the current tab is brought into view again");
         t.down(400,20);t.move(500,20);t.up();float s=t.scroll();t.setTabs(a,en,7);check(t.scroll()==s,"a drag still looks past it while nothing changes");}
        // 2026-11-28: the clock left of the strip (no logo), then the strip, then three 44 px buttons: list, gear, home
        float gx=HeaderTabs.GEAR_L+HeaderTabs.GEAR_W/2,gy=HeaderTabs.TOP+HeaderTabs.H/2;
        check(HeaderTabs.gear(gx,gy)&&!HeaderTabs.gear(gx,60)&&!HeaderTabs.gear(130,gy),"gear button hits only itself");
        check(h.hit(gx,gy)==-1&&HeaderTabs.GEAR_L>=HeaderTabs.RIGHT,"gear sits right of the tab strip");
        float lx=HeaderTabs.LIST_L+HeaderTabs.GEAR_W/2,hx=HeaderTabs.HOME_L+HeaderTabs.GEAR_W/2;
        check(HeaderTabs.list(lx,gy)&&!HeaderTabs.list(gx,gy)&&!HeaderTabs.list(lx,60)&&HeaderTabs.home(hx,gy)&&!HeaderTabs.home(gx,gy)&&!HeaderTabs.gear(lx,gy)&&!HeaderTabs.gear(hx,gy),"list, gear and home each hit only themselves");
        check(HeaderTabs.RIGHT<=HeaderTabs.LIST_L&&HeaderTabs.LIST_L+HeaderTabs.GEAR_W<=HeaderTabs.GEAR_L&&HeaderTabs.GEAR_L+HeaderTabs.GEAR_W<=HeaderTabs.HOME_L&&HeaderTabs.HOME_L+HeaderTabs.GEAR_W<=782,"strip, list, gear, home left to right inside the bar");
        check(HeaderClock.right()==HeaderTabs.LEFT&&HeaderTabs.RIGHT-HeaderTabs.LEFT>=540,"the clock clear of a strip at least 540 px wide (it was 460)");
        // the 12-hour clock's wider cell: the strip's left edge moves right by the difference and still keeps the current tab in view
        float left24=HeaderTabs.LEFT;
        HeaderTabs.clockCell(HeaderClock.cell(true));
        check(HeaderTabs.LEFT==left24+(HeaderClock.cell(true)-HeaderClock.cell(false))&&HeaderTabs.RIGHT-HeaderTabs.LEFT>=510,"a wider clock cell moves the strip's left edge right (still 510 px or more)");
        check(h.hit(HeaderTabs.LEFT-1,gy)==-1&&h.x(0)==HeaderTabs.LEFT-h.scroll(),"the strip is hit and drawn where it now begins");
        h.setTabs(ids,w,n-1);check(h.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"the last tab stays in view in the narrower strip");
        HeaderTabs.clockCell(HeaderClock.cell(false));
        check(HeaderTabs.LEFT==left24,"back on the 24-hour clock the strip has its width again");
        // the next turn's chip at the strip's end (2026-11-30): the strip gives way, the current tab stays in view, taps on the chip are not tabs
        check(!HeaderTabs.onChip(HeaderTabs.STRIP_R-10,gy),"no chip, nothing to tap");
        h.setTabs(ids,w,n-1);HeaderTabs.chip(true);h.setTabs(ids,w,n-1);   // same screen: the chip alone brings its tab back into view
        check(HeaderTabs.RIGHT==HeaderTabs.STRIP_R-HeaderTabs.CHIP_W&&h.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"with the chip the strip is narrower and the current tab still in view");
        check(HeaderTabs.onChip(HeaderTabs.STRIP_R-10,gy)&&h.hit(HeaderTabs.STRIP_R-10,gy)==-1&&HeaderTabs.RIGHT<=HeaderTabs.LIST_L,"the chip is hit as the chip, not as a tab, left of the list button");
        HeaderTabs.chip(false);check(HeaderTabs.RIGHT==HeaderTabs.STRIP_R,"no turn: the strip has its width again");
        // 설정 → 상단 바 로고 (2026-12-01): the logo at the left end, the clock's cell before the list button, the chip left of the clock
        for(boolean twelve:new boolean[]{false,true}){float cell=HeaderClock.cell(twelve);
            HeaderTabs.logoLayout(cell,HeaderTabs.LOGO_W);HeaderTabs.chip(false);
            check(HeaderTabs.LEFT==HeaderTabs.LOGO_W&&HeaderTabs.RIGHT==HeaderTabs.STRIP_R-cell&&HeaderClock.left()==HeaderTabs.RIGHT&&HeaderClock.right()<=HeaderTabs.LIST_L,"logo: the strip from the logo to the clock, the clock before the list button");
            check(HeaderClock.hit(HeaderClock.cx(),gy)&&h.hit(HeaderClock.cx(),gy)==-1&&!HeaderClock.hit(HeaderTabs.LOGO_W/2,gy),"logo: the clock is held where it now stands, not over the logo");
            float t=HeaderClock.digitsWidth(16.9f,8.4f)+(twelve?HeaderClock.GAP+22.3f:0),l=HeaderClock.textLeft(t,twelve);
            check(l>=HeaderClock.left()+HeaderClock.PAD&&l+t<=HeaderClock.right()-HeaderClock.PAD,"logo: the clock text fits its cell");
            HeaderTabs.chip(true);check(HeaderTabs.RIGHT==HeaderClock.left()-HeaderTabs.CHIP_W&&HeaderTabs.onChip(HeaderClock.left()-10,gy)&&!HeaderTabs.onChip(HeaderClock.cx(),gy),"logo: the chip ends where the clock begins");
            h.setTabs(ids,w,n-1);check(h.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"logo: the current tab still in view");
            HeaderTabs.chip(false);}
        HeaderTabs.clockCell(HeaderClock.cell(false));check(HeaderTabs.LEFT==left24&&HeaderClock.left()==0&&HeaderTabs.END==HeaderTabs.STRIP_R,"logo off: as before");
        // 12-17 emulator: a tab cut by the strip's end showed half a word beside the guidance chip; at rest it is left out
        HeaderTabs.chip(200);h.setTabs(ids,w,0);
        int cut=-1;for(int i=0;i<n;i++){float l=h.x(i);if(l<h.visR()&&l+w[i]>h.visR()+0.5f)cut=i;}
        check(cut>0&&!h.shown(cut)&&h.hit((h.x(cut)+h.visR())/2,gy)==-1&&h.shown(0),"a cut tab is not drawn nor taken, the current one is");
        h.down(400,gy);h.move(380,gy,10);check(h.moving()&&h.shown(cut),"while the strip is dragged the cut tabs slide in");
        h.up();check(!h.moving(),"a slow drag ends at rest");HeaderTabs.chip(0);
        // 후방 보기's button: beside the list button, nothing under it, in every header there is (logo, 12-hour clock, chip, the list's 묶음 | 내 순서)
        for(boolean on:new boolean[]{false,true}){HeaderTabs.rearOn=on;float rx=HeaderTabs.REAR_L+HeaderTabs.GEAR_W/2;
            check(HeaderTabs.rear(rx,gy)==on&&!HeaderTabs.rear(rx,60)&&!HeaderTabs.rear(lx,gy)&&!HeaderTabs.list(rx,gy),"the mirror is hit only while it is there");
            for(boolean h12:new boolean[]{false,true})for(float logo:new float[]{0,HeaderTabs.LOGO_W}){float cell=HeaderClock.cell(h12);
                if(logo>0)HeaderTabs.logoLayout(cell,logo);else HeaderTabs.clockCell(cell);
                float end=on?HeaderTabs.REAR_L:HeaderTabs.LIST_L;String at="rear "+on+" 12h "+h12+" logo "+logo;
                HeaderTabs.chip(0);check(HeaderTabs.RIGHT<=end-4&&(logo==0||HeaderClock.right()<=end),at+": the strip and the clock end before it");
                HeaderTabs.chip(HeaderTabs.CHIP_W);check(HeaderTabs.END<=end-4&&HeaderTabs.RIGHT-HeaderTabs.LEFT>=60&&!(on&&HeaderTabs.onChip(rx,gy)),at+": the chip too, "+(HeaderTabs.RIGHT-HeaderTabs.LEFT)+" left for the tabs");
                HeaderTabs.chip(0);check(HeaderTabs.viewL(0)>=HeaderTabs.LEFT&&!(on&&HeaderTabs.view(rx,gy)>=0),at+": the list's two buttons");}
        }
        HeaderTabs.rearOn=false;HeaderTabs.clockCell(HeaderClock.cell(false));HeaderTabs.chip(0);
        // 크루즈 · 차로 (owner 12-29): its room between the tabs and the chip
        {HeaderTabs t=new HeaderTabs();float M=HeaderTabs.CRUISE_PIC,E=HeaderTabs.END;long at=100000;
         check(t.mark(0,at)==0&&HeaderTabs.RIGHT==E,"nothing to show: no room taken");
         HeaderTabs.chip(150);float chip=HeaderTabs.CHIP_L;t.mark(M,at);t.setTabs(ids,w,0);
         check(HeaderTabs.CHIP_L==chip&&HeaderTabs.RIGHT==chip-M,"the mark stands left of the chip, which does not move");
         check(HeaderTabs.onChip(chip+5,gy)&&!HeaderTabs.onChip(chip-5,gy)&&t.hit(chip-5,gy)==-1,"the mark is neither the chip nor a tab");
         HeaderTabs.chip(150);check(t.mark(0,at+1000)==M&&t.mark(M,at+2000)==M&&t.mark(0,at+3000)==M,"gone for a moment: the room stays");
         check(t.mark(0,at+3000+HeaderTabs.MARK_HOLD_MS-1)==M&&t.mark(0,at+3000+HeaderTabs.MARK_HOLD_MS)==0&&HeaderTabs.RIGHT==chip,"gone for good: given back");
         t.setTabs(ids,w,0);t.down(300,gy);check(t.mark(M,at+9000)==0,"a finger on the tabs: nothing moves");t.up();check(t.mark(M,at+9100)==M,"then it comes");
         t.down(300,gy);check(t.mark(0,at+9200)==M&&t.mark(0,at+20000)==M,"nor goes");t.up();check(t.mark(-1,at+20001)==0,"끔: at once");
         // the last tab current: the room takes its place, the tabs move, and a tap in that moment is dropped
         HeaderTabs.chip(0);t.mark(0,at+30000);t.setTabs(ids,w,n-1);float x0=t.x(n-1);t.mark(M,at+31000);t.setTabs(ids,w,n-1);
         check(t.x(n-1)==x0-M&&t.x(n-1)+w[n-1]<=HeaderTabs.RIGHT+0.5f,"the current tab stays in view");
         check(t.justMoved(at+31100)&&!t.justMoved(at+31000+HeaderTabs.MARK_TAP_MS),"a tap right after the tabs moved is not taken");
         // looked past: the user scrolled the current tab away; the mark does not pull the strip back
         HeaderTabs.chip(0);t.mark(-1,at+40000);t.setTabs(ids,w,0);t.down(500,gy);t.move(300,gy);t.up();t.setTabs(ids,w,0);float sc=t.scroll();
         HeaderTabs.chip(0);t.mark(M,at+41000);t.setTabs(ids,w,0);check(sc>0&&t.scroll()==sc&&!t.justMoved(at+41001),"scrolled elsewhere: left there");
         HeaderTabs.chip(0);t.mark(-1,at+42000);}
        System.out.println("PASS "+checks+" header tab checks");
    }
}
