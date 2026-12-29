import com.veloster.vehicle.Tbt;
import com.veloster.vehicle.NaviTurn;

/** The stock navigation's guidance from the ClusterService dump (the layout of a real 2026-11-12 dump, made-up values). */
public final class TbtTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static String dump(String type,String dir,String dist,String sub,String min,String dest){
        return "System Cluster:\n  Locale   = ko_KR\n\nNavigation Cluster:\n  TBT Trap Info:\n    Mobile  Speed = 0\n    OverspeedAlarm= 3\n\n"
            +"  TBT SubInfo:\n    distance      = "+sub+" METER\n    minutes       = "+min+"\n    time type     = 1\n\n"
            +"  TBT SubInfo2:\n    next 1        = 0.0 DISTANCE NONE\n\n"
            +"  TBT Info:\n    Display Type  = "+type+"\n    Side Street   = 0 1 2 3 \n    Direction     = "+dir+"\n    Distance      = "+dist+" METER\n    BarGraph Level= 0\n\n"
            +"  OperationStatus = 1\n  LineInfo = \n  DestName = "+dest+"\n  TurnList = \n  SLIF Navi Info:\n    Speed limit = 0\n";
    }
    /** The same with a CrossName line (방면) after TurnList. */
    static String dump(String type,String dir,String dist,String sub,String min,String dest,String cross){
        return dump(type,dir,dist,sub,min,dest).replace("  TurnList = \n","  TurnList = \n  CrossName = "+cross+"\n");
    }
    public static void main(String[] a){
        String place="0xf4 0x00 0xf5 0xac 0xd0 0xc6 ";   // "공원" in UTF-16LE after the marker
        Tbt.State none=Tbt.parse(dump("NO ROUTE GUIDANCE(COMPASS)","262.5","0.0","0.0","0",""));
        check(!none.active&&!none.maneuver,"no route: nothing to show");
        Tbt.State toDest=Tbt.parse(dump("DIRECTION TO DESTINATION","270.0","0.0","15.5","39",place));
        check(toDest.active&&!toDest.maneuver&&toDest.dest.equals("공원")&&toDest.destKm==15.5f&&toDest.etaMin==39,"destination set, no turn yet: "+toDest.dest);
        Tbt.State left=Tbt.parse(dump("TURN","270.0","300.0","12.0","30",place));
        check(left.maneuver&&left.label.equals("좌회전")&&Tbt.distance(left.metres).equals("300 m")&&Tbt.arrow(left)==270,"turn left in 300 m");
        Tbt.State right=Tbt.parse(dump("PREPARE TURN","90.0","0.8","12.0","30",place));
        check(right.label.equals("우회전")&&Tbt.distance(right.metres).equals("800 m"),"a fraction below 100 reads as km: "+Tbt.distance(right.metres));
        // TURN by Direction, the same steps as the icons 66 / 67 / 68 and the arrow (12-17 car: 22.5 read 우회전)
        String[][] turns={{"22.5","오른쪽 방향"},{"45.0","오른쪽 방향"},{"90.0","우회전"},{"135.0","급우회전"},{"165.0","급우회전"},
            {"180.0","유턴"},{"200.0","급좌회전"},{"270.0","좌회전"},{"315.0","왼쪽 방향"},{"337.5","왼쪽 방향"},{"5.0","직진"},{"-22.5","왼쪽 방향"}};
        for(String[] t:turns){String l=Tbt.parse(dump("TURN",t[0],"300.0","12.0","30",place)).label;check(l.equals(t[1]),"TURN "+t[0]+": "+l);}
        // UNDERPASS LEFT = the side road to the right of an underpass on the left, not into it (owner 12-17 car)
        Tbt.State ul=Tbt.parse(dump("UNDERPASS LEFT","270.0","150.0","4.9","3",place)),ur=Tbt.parse(dump("UNDERPASS RIGHT","90.0","150.0","4.9","3",place));
        check(ul.label.equals("지하차도 옆 오른쪽")&&Tbt.arrow(ul)==45&&Tbt.markSide(ul.mark)==-1,"underpass left: keep right beside it, "+ul.label+" "+Tbt.arrow(ul));
        check(ur.label.equals("지하차도 옆 왼쪽")&&Tbt.arrow(ur)==-45&&Tbt.markSide(ur.mark)==1,"underpass right: keep left beside it");
        check(NaviTurn.ofTbt(ul).code==0x54&&NaviTurn.ofTbt(ur).code==0x55,"underpass: the card's side-road codes");
        check(Tbt.parse(dump("OVERPASS RIGHT","0.0","150.0","4.9","3",place)).label.equals("오른쪽 고가"),"overpass unchanged (not seen on the car)");
        // 방면 (owner 12-17): CrossName from the 11-27 car log (one 0xf0 byte, then UTF-16LE), only with a named maneuver
        String signs="0xf0 0x00 0xac 0x8c 0xb7 0x49 0x00 0x43 0x00 0x2c 0x00 0x20 0x00 0xc4 0xbc 0x5b 0xbe 0x38 0xd6 0x18 0xc2 0xf5 0xac 0xd0 0xc6 0x2c 0x00 0x20 0x00 0x81 0xbd 0x00 0xac 0x8c 0xb7 0x49 0x00 0x43 0x00 ";
        String road="0xf0 0x40 0xc7 0x58 0xd5 0x00 0xb3 0x5c 0xb8 ";
        Tbt.State ulx=Tbt.parse(dump("UNDERPASS LEFT","90.0","300.0","4.9","3",place,signs));
        com.veloster.i18n.UiText.configure("ko","ko");
        check(ulx.toward.equals("가람IC, 별빛호수공원")&&!ulx.road&&Tbt.towardText(ulx).equals("가람IC, 별빛호수공원 방면"),"방면: the first two signs, "+ulx.toward);
        com.veloster.i18n.UiText.configure("en","en");check(Tbt.towardText(ulx).equals("toward 가람IC, 별빛호수공원"),"English: "+Tbt.towardText(ulx));com.veloster.i18n.UiText.configure("auto","en");
        Tbt.State ux=Tbt.parse(dump("U TURN","180.0","300.0","1.0","3",place,road));
        check(ux.road&&Tbt.towardText(ux).equals("은하대로"),"a road's name as it is: "+Tbt.towardText(ux));
        check(Tbt.parse(dump("Unknown display type(0x48)","0.0","400.0","1.0","3",place,road)).toward.isEmpty(),"no 방면 at a projection icon (still the last maneuver's on the car)");
        check(left.toward.isEmpty(),"none without CrossName");
        check(Tbt.parse(dump("DIRECTION TO DESTINATION","270.0","0.0","15.5","39","0xf4 0x00 0xf5 0xac 0xd0 0xc6 0x00 0x00 ")).dest.equals("공원"),"DestName with the 0xf4 0x00 marker still reads");
        Tbt.State exit=Tbt.parse(dump("EXIT RIGHT","0.0","1500.0","12.0","30",place));
        check(exit.label.equals("오른쪽 출구")&&Tbt.arrow(exit)==45&&Tbt.distance(exit.metres).equals("1.5 km"),"exit right");
        Tbt.State u=Tbt.parse(dump("U TURN","180.0","200.0","1.0","3",place));
        check(u.label.equals("유턴")&&Tbt.arrow(u)==180,"u-turn");
        Tbt.State iconR=Tbt.parse(dump("Unknown display type(0x43)","0.0","500.0","2.9","1",place));   // icon 67: right
        check(iconR.maneuver&&iconR.label.equals("우회전")&&Tbt.arrow(iconR)==90,"projection icon 67: a right turn");
        Tbt.State sl=Tbt.parse(dump("Unknown display type(0x47)","0.0","500.0","2.9","1",place));   // icon 71: slight left
        check(sl.label.equals("왼쪽 방향")&&Tbt.arrow(sl)==-45,"projection icon 71: slight left");
        check(Tbt.parse(dump("Unknown display type(0x51)","0.0","900.0","2.9","1",place)).label.equals("오른쪽 출구"),"icon 81: exit right");
        Tbt.State kr=Tbt.parse(dump("Unknown display type(0x5b)","0.0","600.0","2.9","1",place));   // icon 91, seen on the car 2026-11-27
        check(kr.active&&kr.maneuver&&kr.metres==600&&Tbt.arrow(kr)==0&&kr.label.equals("지하차도 진입")&&Tbt.markKind(kr.mark)==Tbt.MARK_UNDER&&Tbt.markSide(kr.mark)==0,
            "icon 91: straight into an underpass (engine ico 40, 12-05), not a left exit (12-17)");
        check(NaviTurn.ofTbt(kr).mark==kr.mark&&NaviTurn.ofTbt(kr).angle==0,"the card: the same straight underpass");
        check(Float.isNaN(Tbt.parse(dump("ARRIVED","0.0","65535.15","1.0","1",place).replace("65535.15 METER","65535.15 unknown scale(0x0f)")).metres),"ARRIVED's unknown scale: no distance");
        Tbt.State r84=Tbt.parse(dump("Unknown display type(0x54)","0.0","400.0","2.9","1",place));
        check(r84.label.equals("오른쪽 진출")&&Tbt.arrow(r84)==45,"icon 84: a right-hand exit / ramp");
        Tbt.State unk=Tbt.parse(dump("Unknown display type(0x55)","0.0","400.0","2.9","1",place));
        check(unk.active&&unk.label.equals("다음 안내")&&Tbt.arrow(unk)==0,"an icon we can't name: guidance, straight arrow");
        check(!Tbt.parse(dump("Unknown display type(0x5b)","0.0","0.0","0.0","0","")).active,"domestic code without a distance: none");
        check(Tbt.parse(dump("TURN","270.0","300.0","12.0","",place)).etaMin<0,"no minutes sent: none shown, not 0");
        check(Tbt.parse("garbage").active==false&&Tbt.parse(null)==Tbt.NONE,"unreadable text");
        // whole km (car 12-17): "1.0 KILO METER" read as 1 m showed 0 m at 1.0 / 4.0 km
        Tbt.State km1=Tbt.parse(dump("Unknown display type(0x54)","0.0","1.0","12.0","1",place).replace("= 1.0 METER","= 1.0 KILO METER"));
        check(km1.metres==1000&&Tbt.distance(km1.metres).equals("1.0 km"),"1.0 KILO METER: "+km1.metres);
        check(Tbt.parse(dump("Unknown display type(0x5b)","0.0","5.5","12.0","1",place).replace("= 5.5 METER","= 5.5 KILO METER")).metres==5500,"5.5 KILO METER");
        check(Tbt.parse(dump("TURN","90.0","200.0","900.0","40",place).replace("900.0 METER","900.0 DISTANCE NONE")).destKm==0.9f,"under 1 km to go: metres (12-17)");
        // a sudden 0 m from 900 m of the same exit: keep 900 until a real one comes; a countdown to 0 is arrival
        String ex84="EXIT RIGHT";   // a named maneuver (a projection icon at 0 is no guidance at all, parse)
        Tbt.set(Tbt.parse(dump(ex84,"0.0","900.0","1.0","1",place)),100);
        check(Tbt.set(Tbt.parse(dump(ex84,"0.0","0.0","1.0","1",place)),1600)&&Tbt.current(1600).metres==900,"900 then 0: held at 900");
        check(Tbt.set(Tbt.parse(dump(ex84,"0.0","0.0","1.0","1",place)),3100)&&Tbt.current(3100).metres==900,"still 0: still 900");
        check(!Tbt.set(Tbt.parse(dump(ex84,"0.0","800.0","1.0","1",place)),4600)&&Tbt.current(4600).metres==800,"a real value again: 800");
        Tbt.set(Tbt.parse(dump("TURN","22.5","20.0","1.0","1",place)),10000);
        check(!Tbt.set(Tbt.parse(dump("TURN","22.5","0.0","1.0","1",place)),11500)&&Tbt.current(11500).metres==0,"20 then 0: arrival shows 0 m");
        Tbt.set(Tbt.parse(dump("TURN","22.5","300.0","1.0","1",place)),20000);
        check(!Tbt.set(Tbt.parse(dump("U TURN","180.0","0.0","1.0","1",place)),21500),"another maneuver's 0: not held");
        Tbt.set(Tbt.parse(dump("TURN","22.5","300.0","1.0","1",place)),30000);
        check(!Tbt.set(Tbt.parse(dump("TURN","22.5","0.0","1.0","1",place)),40000),"after a gap (stale): not held");
        Tbt.set(left,1000);check(Tbt.current(2000)==left&&Tbt.current(1000+7000)==Tbt.NONE,"a stale reading drops");
        // the phone's HUD line (CarOutlet.naviLine, 2026-12-11): the turn, what is left, a camera; {"navi":0} with none
        String cp="12-01 12:00:00.530 I/CoNA    ( 1058): E 12:00:00.53 [NEngRG][P][Camera][100002] [pos:1,2 ";
        // the arrival time (12-17): time type 1's minutes = its minute; the hour from now, the nearest such time ahead
        check(Tbt.eta(40,14,38).equals("14:40")&&Tbt.eta(5,14,50).equals("15:05")&&Tbt.eta(10,23,55).equals("0:10")&&Tbt.eta(38,14,38).equals("14:38"),"eta: nearest future time");
        check(Tbt.parse(dump("TURN","90.0","200.0","12.0","255",place).replace("time type     = 1","time type     = 3")).etaMin<0,"time type 3 (255, no route): none");
        check(Tbt.parse(dump("TURN","90.0","200.0","12.0","41",place).replace("time type     = 1","time type     = 2")).etaMin<0,"another time type, not seen: none, not a guess");
        long now1438=new java.util.GregorianCalendar(2026,11,1,14,38).getTimeInMillis();
        com.veloster.i18n.UiText.configure("ko","ko");check(Tbt.etaText(toDest,now1438).equals("도착 14:39"),"band text: "+Tbt.etaText(toDest,now1438));com.veloster.i18n.UiText.configure("auto","en");
        check(com.veloster.vehicle.CarOutlet.naviLine(none,com.veloster.vehicle.SpeedCam.NONE).equals("{\"navi\":0}"),"nothing: navi 0");
        String l1=com.veloster.vehicle.CarOutlet.naviLine(left,com.veloster.vehicle.SpeedCam.NONE,now1438);
        check(l1.equals("{\"navi\":1,\"t\":\"좌회전\",\"a\":270,\"m\":300,\"dk\":12.0,\"eta\":\"15:30\",\"way\":1}"),"a turn and what is left: "+l1);
        // owner 12-18 (시안 A): no turn on the way to the destination = the pin, what is left as its distance, the arrival
        String ld=com.veloster.vehicle.CarOutlet.naviLine(toDest,com.veloster.vehicle.SpeedCam.NONE,now1438);
        check(Tbt.toDest(toDest)&&ld.equals("{\"navi\":1,\"t\":\"목적지까지\",\"a\":0,\"m\":15500,\"k\":64,\"dk\":15.5,\"eta\":\"14:39\",\"way\":1}"),"no turn yet: the pin and what is left, "+ld);
        Tbt.State noRoute=Tbt.parse(dump("DIRECTION TO DESTINATION","0.0","0.0","11.4","255",place).replace("time type     = 1","time type     = 3"));
        String lr=com.veloster.vehicle.CarOutlet.naviLine(noRoute,com.veloster.vehicle.SpeedCam.NONE,now1438);
        check(!Tbt.toDest(noRoute)&&!lr.contains("\"t\""),"time type 3 (no route): no pin, "+lr);
        check(!Tbt.toDest(left)&&!Tbt.toDest(none),"a turn or no route: not toDest");
        NaviTurn dt=NaviTurn.ofTbt(toDest);check(dt!=null&&dt.active()&&dt.distanceText().equals("15.5 km")&&Tbt.markKind(Tbt.DEST_MARK)==Tbt.MARK_DEST,"내 차 3D card: the pin and 15.5 km");
        check(NaviTurn.ofTbt(noRoute)==null,"내 차 3D card: nothing without a route");
        Tbt.State near=Tbt.parse(dump("DIRECTION TO DESTINATION","0.0","0.0","900.0","40",place).replace("900.0 METER","900.0 DISTANCE NONE"));
        check(com.veloster.vehicle.CarOutlet.naviLine(near,com.veloster.vehicle.SpeedCam.NONE,now1438).contains("\"m\":900,"),"under 1 km to the destination: 900 m");
        // owner 12-18: a 0 that is not held (20 m before it) is "0 m" with its arrow, on the phone and the car alike
        Tbt.State zero=Tbt.parse(dump("TURN","90.0","0.0","12.0","30",place));
        String lz=com.veloster.vehicle.CarOutlet.naviLine(zero,com.veloster.vehicle.SpeedCam.NONE,now1438);
        check(Tbt.distance(0).equals("0 m")&&Tbt.distance(Float.NaN).isEmpty()&&lz.contains("\"t\":\"우회전\",\"a\":90,\"m\":0"),"0 m: the turn goes to the phone, "+lz);
        check(NaviTurn.ofTbt(zero).active()&&NaviTurn.ofTbt(zero).distanceText().equals("0 m"),"내 차 3D card: 0 m");
        Tbt.State arrived=Tbt.parse(dump("ARRIVED","0.0","65535.15 unknown scale(0x0f)","0.0","40",place).replace("65535.15 unknown scale(0x0f) METER","65535.15 unknown scale(0x0f)"));
        check(arrived.maneuver&&Float.isNaN(arrived.metres)&&!com.veloster.vehicle.CarOutlet.naviLine(arrived,com.veloster.vehicle.SpeedCam.NONE,now1438).contains("\"t\""),"ARRIVED (no distance): as before");
        String l2=com.veloster.vehicle.CarOutlet.naviLine(Tbt.parse(dump("TURN","90.0","1234.0","12.0","30",place)),com.veloster.vehicle.SpeedCam.parse(cp+"ico:1 cam:110928 lnk:6292993 rd:4899 rt:220 spdLmt:80 avgSpd:84 orgSpdLmt:80 chkType:1 startT:255 endT:255]"));
        check(l2.contains("\"m\":1200,")&&l2.endsWith(",\"lim\":80,\"cam\":4900,\"avg\":84,\"over\":true,\"way\":1}"),"1.2 km in 100 m steps, a section over its limit: "+l2);
        String l3=com.veloster.vehicle.CarOutlet.naviLine(none,com.veloster.vehicle.SpeedCam.parse(cp+"ico:101 cam:924 lnk:6291968 rd:91 rt:4294967295 spdLmt:60 orgSpdLmt:60 chkType:0 startT:255 endT:255]"));
        check(l3.equals("{\"navi\":1,\"lim\":60,\"cam\":90}"),"a camera without a route: "+l3);
        String l4=com.veloster.vehicle.CarOutlet.naviLine(Tbt.parse(dump("Unknown display type(0x63)","0.0","300.0","12.0","30",place)),com.veloster.vehicle.SpeedCam.NONE);
        check(l4.contains("\"a\":90,\"m\":300,\"k\":16,")&&!l1.contains("\"k\""),"a roundabout's mark for the phone (Tbt.mark), none for a turn: "+l4);
        System.out.println("PASS "+checks+" guidance checks");
    }
}
