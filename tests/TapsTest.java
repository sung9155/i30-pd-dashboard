import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.HeaderTabs;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.Taps;

/** 화면 설명 · 이름으로 누르기: find by id or text, the dump's lines, the touch a press makes, and that a box placed from the
 *  layout functions is the place the touch code hit-tests (a press lands where the finger would). */
public final class TapsTest {
    public static void main(String[] args){
        Taps t=new Taps();t.head="screen 3 레이스";t.values="차량 속도 0 km/h";
        t.add("head.gear","설정","",HeaderTabs.GEAR_L,HeaderTabs.TOP,HeaderTabs.GEAR_L+HeaderTabs.GEAR_W,HeaderTabs.TOP+HeaderTabs.H,Taps.TAP);
        t.add("tab.3","레이스","current",200,8,260,46,Taps.TAP|Taps.HOLD);
        t.add("tab.4","레이스","",270,8,330,46,Taps.TAP);
        t.add("body","레이스","",0,52,800,480,Taps.TAP|Taps.HOLD|Taps.SWIPE);
        assert t.find("HEAD.GEAR")!=null&&t.find("설정").id.equals("head.gear");
        assert t.find("레이스")==null:"two with that text: no guess";
        assert t.find("nothing")==null;
        t.add("set.16","폰 화면 전환 효과 끔","",0,0,1,1,Taps.TAP);
        assert t.find("폰화면전환효과").id.equals("set.16"):"a toggle row by its name, the state after it";
        assert t.find("레")==null:"a start several have: no guess";
        t.list.remove(t.list.size()-1);
        String s=t.text();
        assert s.startsWith("UI screen 3 레이스\nUI values 차량 속도 0 km/h\n");
        assert s.contains("UI tab.3 \"레이스\" [200,8 260,46] current tap hold\n");
        assert s.endsWith("UI end 4 elements");

        Taps.El g=t.find("head.gear");
        float[][] tap=Taps.gesture(g,"tap",1200,240),hold=Taps.gesture(g,"hold",1200,240),left=Taps.gesture(t.find("body"),"left",1200,240);
        assert tap.length==2&&tap[1][2]<100&&HeaderTabs.gear(tap[0][0],tap[0][1])&&HeaderTabs.gear(tap[1][0],tap[1][1]);
        assert hold.length==2&&hold[1][2]==1200;
        float dx=left[left.length-1][0]-left[0][0];
        assert dx<=-60&&left[0][1]==left[left.length-1][1]&&left[0][1]>52:"the body's swipe: 60 px sideways at least, below the header";
        assert Taps.gesture(g,"sideways",1200,240)==null;

        // every settings category box from catTop is the one SettingsLayout.cat takes, every list tile ClusterPicker.hit's
        for(int i=0;i<SettingsLayout.CATS.length;i++)if(SettingsLayout.shown(i)){float c=SettingsLayout.catTop(i);
            assert SettingsLayout.cat(SettingsLayout.CAT_L+SettingsLayout.CAT_W/2,c+SettingsLayout.CAT_H/2)==i:"cat "+i;}
        for(int i=0;i<ClusterPicker.SLOTS;i++)assert ClusterPicker.hit(ClusterPicker.left(i)+ClusterPicker.TILE_W/2,ClusterPicker.top(i)+ClusterPicker.TILE_H/2)==i;
        for(int cat:new int[]{SettingsLayout.MODE,SettingsLayout.LANG,SettingsLayout.RPM,SettingsLayout.DIAG})for(int p=0;p<SettingsLayout.count(cat);p++){
            float x=SettingsLayout.left(cat,p)+SettingsLayout.itemW(cat,p)/2,y=SettingsLayout.top(cat,p)+SettingsLayout.itemH(cat)/2;
            if(y<=SettingsLayout.BOTTOM)assert SettingsLayout.item(cat,x,y,0)==p:"row "+cat+"."+p;}
        float y=SettingsLayout.TOP+100;
        assert SettingsLayout.stepZone(SettingsLayout.stepMinusL()+SettingsLayout.STEP_W/2)==1&&SettingsLayout.stepZone(SettingsLayout.stepPlusL()+SettingsLayout.STEP_W/2)==2&&SettingsLayout.stepZone(SettingsLayout.defL()+SettingsLayout.DEF_W/2)==0;
        for(int n=2;n<=3;n++)for(int k=0;k<n;k++)assert SettingsLayout.segHit(SettingsLayout.segL(n,k)+SettingsLayout.SEG_W/2,n)==k;
        assert SettingsLayout.screenZone(SettingsLayout.upBtnL()+SettingsLayout.SBTN_W/2)==1&&SettingsLayout.screenZone(SettingsLayout.downBtnL()+SettingsLayout.SBTN_W/2)==2&&SettingsLayout.screenZone((SettingsLayout.useL()+SettingsLayout.upBtnL()-2)/2)==4;
        // boxes / probe: a hit test's own places, each answer's box; its centre hit-tests back to the answer
        Taps p=new Taps();
        p.probe("sheet.shape",new Taps.Hit(){public int at(float x,float y){return SettingsLayout.hitForm(x,y,SettingsLayout.FORM_SLOTS);}},null,"",Taps.TAP);
        assert p.list.size()==SettingsLayout.FORM_SLOTS.length:"one per shape "+p.list.size();   // -1 (on the sheet) and -2 (outside) are not places
        for(Taps.El e:p.list){int k=Integer.parseInt(e.id.substring(12));float[] b=SettingsLayout.tile5(SettingsLayout.FORM_SLOTS[k]);
            assert SettingsLayout.hitForm(e.cx(),e.cy(),SettingsLayout.FORM_SLOTS)==k&&Math.abs(e.l-b[0])<=4&&Math.abs(e.r-b[2])<=4&&Math.abs(e.t-b[1])<=4&&Math.abs(e.b-b[3])<=4:e.id;}
        p=new Taps();p.halves(400);assert p.find("look.prev").cx()<400&&p.find("look.next").cx()>400;
        System.out.println("TapsTest PASS "+y);
    }
}
