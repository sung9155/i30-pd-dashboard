import com.veloster.vehicle.SpeedCam;
import java.util.Calendar;

/** 단속 카메라 · 구간단속 from the stock navi's log lines (the car's 2026-12-01 lines, position left out). */
public final class SpeedCamTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static final String P="12-01 12:00:30.710 I/Navi    ( 1038): E  [ccos::HResult HGuidanceProxy::: 1985] [NEngRG][P][Camera][100001] [pos:0,0,0 ";
    public static void main(String[] a){
        SpeedCam.State cam=SpeedCam.parse(P+"ico:101 cam:123 lnk:1234567 rd:91 rt:4294967295 spdLmt:60 orgSpdLmt:60 chkType:0 startT:255 endT:255]");
        check(cam!=null&&cam.on&&cam.limit==60&&cam.metres==91&&!cam.section()&&!cam.over(),"a 60 camera in 91 m");
        check(SpeedCam.distance(cam.metres).equals("90 m"),"10 m steps: "+SpeedCam.distance(cam.metres));
        SpeedCam.State fast=SpeedCam.parse(P+"ico:101 cam:12345 lnk:1234568 rd:303 rt:4294967295 spdLmt:60 orgSpdLmt:60 OverSpeed chkType:0 startT:255 endT:255]");
        check(fast.over()&&!fast.section(),"the navi's OverSpeed: too fast at a camera");
        SpeedCam.State sec=SpeedCam.parse(P+"ico:1 cam:123456 lnk:1234569 rd:4899 rt:220 spdLmt:80 avgSpd:76 orgSpdLmt:80 chkType:1 startT:255 endT:255]");
        check(sec.section()&&sec.avg==76&&sec.limit==80&&!sec.over()&&SpeedCam.distance(sec.metres).equals("4.9 km"),"section: average 76 of 80, 4.9 km left");
        SpeedCam.State secHot=SpeedCam.parse(P+"ico:1 cam:123456 lnk:1234569 rd:900 rt:40 spdLmt:80 avgSpd:84 orgSpdLmt:80 chkType:1 startT:255 endT:255]");
        check(secHot.over(),"section average above the limit: red");
        SpeedCam.State two=SpeedCam.parse(P+"ico:102 cam:1 lnk:1 rd:120 rt:4294967295 spdLmt:80 orgSpdLmt:80 chkType:0 startT:255 endT:255][pos:0,0,0 ico:1 cam:2 lnk:2 rd:5000 rt:220 spdLmt:80 avgSpd:0 orgSpdLmt:80 chkType:1 startT:255 endT:255]");
        check(two.metres==120&&!two.section(),"two listed: the first (nearest)");
        check(SpeedCam.parse("12-01 12:00:22.530 I/CoNA    ( 1058): E 12:00:22.53 [ccos::navi::guide::HGuidanceUp: 1660] [NEngRG][S][Camera][100002] CameraInfo need guide. count:1")==null,"no block: not a camera line");
        check(SpeedCam.parse(P+"ico:101 rd:91 spdLmt:0 orgSpdLmt:0 chkType:0]")==null,"limit 0: ignored");
        check(SpeedCam.parse("I/Navi: some other line")==null,"other lines");
        long t0=1000000;SpeedCam.set(cam,t0);
        check(SpeedCam.current(t0+3000).on&&!SpeedCam.current(t0+4500).on,"gone 4 s after the last line (camera passed)");
        Calendar now=Calendar.getInstance();now.set(2026,11,1,12,0,31);now.set(Calendar.MILLISECOND,0);
        check(now.getTimeInMillis()-SpeedCam.stamp(P,now)==290,"line clock: "+(now.getTimeInMillis()-SpeedCam.stamp(P,now)));
        check(SpeedCam.stamp("garbage",now)<0,"no clock");
        check(SpeedCam.key(SpeedCam.NONE)==0&&SpeedCam.key(sec)!=SpeedCam.key(secHot),"window hash");
        System.out.println("SpeedCamTest: ok");
    }
}
