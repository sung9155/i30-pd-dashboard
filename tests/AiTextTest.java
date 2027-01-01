// SPDX-License-Identifier: GPL-3.0-only
import com.i30pd.seconddisplay.AiText;
import com.i30pd.seconddisplay.DriveLog;
import com.i30pd.seconddisplay.LastCar;
import com.veloster.i18n.UiText;
import java.util.ArrayList;
import java.util.List;

/** AI 질문 글: every line with made-up values, the lines gone without them, wrong codes, an empty symptom, and nothing in it that says
 *  where, when or which car. */
public final class AiTextTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static void has(String t,String s){check(t.contains(s),"missing \""+s+"\" in:\n"+t);}
    private static void not(String t,String s){check(!t.contains(s),"has \""+s+"\" in:\n"+t);}
    static final long T0=1_700_000_000_000L;
    static DriveLog.Trip trip(int daysAgo,double boost){
        DriveLog.Trip t=new DriveLog.Trip();t.start=T0-daysAgo*86400000L;t.ms=34*60000;t.end=t.start+t.ms;t.km=21.6;t.maxKmh=123;t.fuelKm=21.6;t.fuelL=2;
        t.maxBoost=boost;t.maxRpm=4350+daysAgo;t.maxCool=92;t.maxOil=101;t.smooth=84;t.launches=1;return t;
    }
    public static void main(String[] a){
        UiText.configure("ko","ko");
        DriveLog.Trip s=trip(0,0.42);s.bat.feed(78,12.4,false);s.bat.feed(83,14.6,false);
        List<DriveLog.Trip> l=new ArrayList<DriveLog.Trip>();l.add(s);for(int i=1;i<=12;i++)l.add(trip(i,i>10?9.99:1.09+i*.01));
        LastCar c=new LastCar();double[] v={42310,46,388,35,35,33,34,12.6,83.3,88.9};System.arraycopy(v,0,c.v,0,v.length);c.at=s.end;c.maint="엔진오일 · 필터";c.maintDue=43510;
        String car="현대 i30 PD · 1.6 터보 · 7단 DCT",t=AiText.make(" 추월할 때 힘이 약함 ","p0299, P0299",car,s,l,c,s.end+60000);
        for(String x:new String[]{"[증상]\n추월할 때 힘이 약함\n","[고장 코드]\nP0299 · 터보 과급 압력 부족 (언더부스트)\n내가 적은 코드","[차]\n"+car+"\n주행거리 약 42,000 km\n",
            "[이번 주행]  괄호는 이전 10회 범위\n거리 21.6 km · 34분 · 평균 38 km/h\n부스트 최고 0.42 bar (1.10~1.19)\n","냉각수 최고 92 °C (92)\n","엔진오일 최고 101 °C","연비 10.8 km/L (10.8)","승차감 84 % (84), 높을수록",
            "급가속 1회 · 급제동 0회","주행 중 충전율 78 → 83 % · 전압 12.4~14.6 V\n마지막 전압 12.6 V","[차 상태]  마지막으로 받은 값, 하루 안\n연료 46 %\n타이어 앞 35·35 / 뒤 33·34 psi\nDCT 클러치 잔량 홀수단 83.3 % · 짝수단 88.9 %\n정비: 엔진오일 · 필터 1,200 km 남음\n"})has(t,x);
        check(t.split("P0299").length==2,"a code once");
        // never: the exact odometer, the top speed, a date, a clock time
        for(String x:new String[]{"42310","42,310","123","최고 속도","2023","—","null","NaN"})not(t,x);
        check(!t.matches("(?s).*\\d{1,2}:\\d{2}.*")&&!t.matches("(?s).*\\d{2}-\\d{2}.*"),"no date, no time of day");
        // an older drive is not called this one; a state of days ago says so
        String old=AiText.make("","",car,l.get(3),l,c,s.end+3*86400000L+1);has(old,"[고른 주행]  괄호는 이전 9회 범위");not(old,"[이번 주행]");has(old,"마지막으로 받은 값, 3일 전");
        // nothing typed, nothing received: no value is made up
        String none=AiText.make("  ",null,null,null,new ArrayList<DriveLog.Trip>(),new LastCar(),T0);
        has(none,"[증상]\n적지 않음\n");has(none,"[고장 코드]\n적지 않음 (조회했는지 모름)\n");for(String x:new String[]{"[차]","주행","배터리","[차 상태]","bar","—"})not(none.replace("최고값은 주행",""),x);
        DriveLog.Trip p=new DriveLog.Trip();p.start=T0;p.ms=600000;p.km=5;List<DriveLog.Trip> one=new ArrayList<DriveLog.Trip>();one.add(p);
        LastCar few=new LastCar();few.at=T0;few.v[LastCar.FUEL]=46;String part=AiText.make("","",car,p,one,few,T0+1);
        has(part,"[이번 주행]\n거리 5.0 km · 10분 · 평균 30 km/h\n급가속 0회");has(part,"연료 46 %");for(String x:new String[]{"부스트","냉각수","엔진오일","연비","승차감","타이어","클러치","정비","[12V","주행거리","괄호","—"})not(part,x);
        // codes: the form, any letter case, no near misses
        check(AiText.codes("p0299 C1611-00/u0100,P0299").size()==3&&!AiText.wrong("p0299 C1611-00/u0100"),"codes");
        for(String x:new String[]{"P029","P0G99","P02999","X0299","P4299","언더부스트","0299"})check(AiText.codes(x).isEmpty()&&AiText.wrong(x),"not a code: "+x);
        check(!AiText.wrong("")&&!AiText.wrong(null)&&!AiText.wrong(" , "),"empty is no mistake");check(AiText.wrong("P0299 P12")&&AiText.codes("P0299 P12").size()==1,"one good, one not");
        // what names a car or a person, typed by the user (made up)
        String m=AiText.make("ABCDE12FGHJ345678 12가 3456 서울123나4567 010-0000-0000 a.b@example.com 00:11:22:AA:BB:CC 떨림","",car,null,l,c,T0);
        has(m,"<차대번호> <차량 번호> 서울<차량 번호> <전화번호> <메일> <MAC> 떨림");for(String x:new String[]{"ABCDE12","3456","4567","example","0000"})not(m,x);
        has(AiText.make("120 km/h 3단 4000 rpm 떨림","",car,null,l,c,T0),"120 km/h 3단 4000 rpm 떨림");
        has(AiText.make("줄\n하나","",car,null,l,c,T0),"[증상]\n줄 하나\n");
        UiText.configure("en","en");check(AiText.mask("12가3456 a@b.example.com").equals("<number plate> <mail>"),"masked in English");
        // English: every line
        UiText.configure("en","en");c.maint="엔진오일 · 필터";String e=AiText.make("","P0299",null,s,l,c,s.end);UiText.configure("ko","ko");
        check(!e.matches("(?s).*[가-힣].*"),"Korean left in the English text:\n"+e);has(e,"(1.10~1.19)");
        if(a.length>0)System.out.println(t+"\n\n----\n"+e);
        System.out.println("PASS AiTextTest");
    }
}
