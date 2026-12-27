import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.NaviDest;
import com.veloster.vehicle.Telemetry;

/** 내비 목적지 (from upstream 7c68a868): the phone's dest command checked like upstream's Destination, sent only while stopped,
 *  2.5 s apart, an id once; no receiver: unavailable. */
public final class NaviDestTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static long clock=10000;static int sent;static boolean present=true;static NaviDest last;
    static String line(String id,String t,String n,String a,String la,String lo){
        return "{\"cmd\":\"dest\",\"id\":\""+id+"\",\"t\":\""+t+"\",\"n\":\""+n+"\",\"a\":\""+a+"\",\"la\":\""+la+"\",\"lo\":\""+lo+"\"}";}
    static String r(String ack){int i=ack.indexOf("\"r\":\"");return ack.substring(i+5,ack.indexOf('"',i+5));}
    public static void main(String[] args){
        Telemetry t=new Telemetry();
        NaviDest.sink=new NaviDest.Sink(){public boolean present(){return present;}public boolean send(NaviDest d){sent++;last=d;return true;}public long now(){return clock;}};
        String home=line("0123456789abcdef","route","서울역","서울 중구 한강대로 405","37.5547","126.9706");
        check(r(CarOutlet.command(home)).equals("wait"),"no car data: wait");
        NaviDest.data=t;
        check(r(CarOutlet.command(home)).equals("wait"),"no speed yet: wait");
        t.tm(7,30,true,clock);
        check(r(CarOutlet.command(home)).equals("moving"),"moving: not sent");
        t.tm(7,0,true,clock);
        String a=CarOutlet.command(home);
        check(r(a).equals("sent")&&a.contains("\"id\":\"0123456789abcdef\"")&&sent==1,"stopped: sent, the id back: "+a);
        check(last.route&&last.action().endsWith("ACTION_ROUTE_SEARCH")&&"37.5547".equals(last.extras()[3]),"a place: route search with the coordinates as text");
        check(r(CarOutlet.command(home)).equals("dup"),"the same id again: dup");
        String words=line("00000000000000aa","search","서울역","","","");
        clock+=1000;t.tm(7,0,true,clock);
        check(r(CarOutlet.command(words)).equals("slow"),"under 2.5 s: slow");
        clock+=2000;t.tm(7,0,true,clock);
        check(r(CarOutlet.command(words)).equals("sent")&&!last.route&&last.action().endsWith("ACTION_SEARCH")&&"서울역".equals(last.extras()[1]),"words only: the navi searches");
        clock+=3000;t.tm(7,0,true,clock);present=false;
        check(r(CarOutlet.command(line("00000000000000bb","search","부산역","","",""))).equals("unavailable")&&sent==2,"no receiver: unavailable");
        present=true;
        check(r(CarOutlet.command(line("00000000000000cc","route","도쿄","","35.68","139.69"))).equals("bad"),"outside Korea: bad");
        check(r(CarOutlet.command(line("00000000000000cc","search","부산역","주소","",""))).equals("bad"),"a search with an address: bad");
        check(r(CarOutlet.command(line("00000000000000cc","search"," 부산역","","",""))).equals("bad"),"untrimmed: bad");
        check(r(CarOutlet.command(line("00000000000000cc","search","부산\\u0007역","","",""))).equals("bad"),"a control character: bad");
        check(r(CarOutlet.command(line("XYZ","search","부산역","","",""))).equals("bad"),"a bad id: bad");
        // 경유지 (owner 12-27): a place, only while a route is guided
        clock+=3000;t.tm(7,0,true,clock);String way=line("00000000000000ee","way","가상역","가상시 1","37.5","127.0");
        check(r(CarOutlet.command(way)).equals("noroute")&&sent==2,"no guidance: not sent");
        com.veloster.vehicle.Tbt.set(com.veloster.vehicle.Tbt.parse("Navigation Cluster:\n  TBT Info:\n    Display Type = TURN\n    Direction = 90.0\n    Distance = 300.0\n  TBT SubInfo:\n    distance = 3.4\n"),clock);
        check(r(CarOutlet.command(way)).equals("sent")&&last.way&&last.action().endsWith("ACTION_WAY_POINT")&&java.util.Arrays.asList(last.extras()).contains("ADDRESS"),"guiding: a way point");
        check(CarOutlet.naviLine(com.veloster.vehicle.Tbt.current(clock),com.veloster.vehicle.SpeedCam.NONE).contains("\"way\":1"),"the phone is told");
        clock+=3000;t.tm(7,0,true,clock);
        check(r(CarOutlet.command(line("00000000000000ef","way","가상역","","",""))).equals("bad"),"a way point without coordinates: bad");
        clock+=3000;t.tm(7,0,true,clock);clock+=3000;
        check(r(CarOutlet.command(line("00000000000000dd","search","부산역","","",""))).equals("wait"),"the speed 3 s old: wait");
        System.out.println("PASS: NaviDestTest");
    }
}
