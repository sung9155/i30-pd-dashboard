import com.veloster.vehicle.ClutchLife;

/** DCT 클러치 잔량 추이 (ClutchLife): the first value is a point, one a day at most, only on a 1 % move, never a day back or an
 *  out-of-range side; the text reads back, a broken point is skipped, a jump up reads as a replacement, the oldest go past MAX. */
public final class ClutchLifeTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a){
        ClutchLife.Recorder r=new ClutchLife.Recorder();
        String s=r.feed(null,20261210,123456.4f,43,48);
        check("20261210 123456 43 48;".equals(s),"first point: "+s);
        check(r.feed(s,20261210,123500,42,47)==null,"the same day: none");
        check(r.feed(s,20261211,123600,43.4f,48.4f)==null,"under 1 %: none");
        check(r.feed(s,20261209,123600,30,30)==null,"a day back: none");
        check(r.feed(s,20261212,123700,Float.NaN,47)==null&&r.feed(s,20261212,123700,101,47)==null,"a side missing or over 100: none");
        String t=r.feed(s,20261212,Float.NaN,43,47);
        check((s+"20261212 -1 43 47;").equals(t),"a 1 % move the next day, no odometer: "+t);
        ClutchLife.Log l=ClutchLife.parse(t+"junk;2026 1;");
        check(l.n==2&&l.km[0]==123456&&l.km[1]==-1&&l.odd[1]==43&&l.even[1]==47&&l.day[1]==20261212,"reads back, broken points skipped");
        check(ClutchLife.parse(null).n==0&&ClutchLife.parse("").n==0,"empty");
        ClutchLife.Recorder fresh=new ClutchLife.Recorder();
        check(fresh.feed(t,20261212,1,47,47)==null,"a new recorder takes the last point from the stored text");
        String j=fresh.feed(t,20261213,110000,97,98);ClutchLife.Log jl=ClutchLife.parse(j);
        check(jl.n==3&&jl.replaced(2)&&!jl.replaced(1)&&!jl.replaced(0),"a rise of 10 or more: replaced");
        StringBuilder b=new StringBuilder();for(int i=0;i<500;i++)b.append(20200101+i).append(" ").append(i).append(" 90 90;");
        ClutchLife.Recorder c=new ClutchLife.Recorder();String m=c.feed(b.toString(),20300101,9999,80,80);ClutchLife.Log ml=ClutchLife.parse(m);
        check(ml.n==500&&ml.day[0]==20200102&&ml.odd[499]==80,"past 500 the oldest goes: "+ml.n+" "+ml.day[0]);
        System.out.println("PASS ClutchLifeTest: "+s.length()+" bytes a point");
    }
}
