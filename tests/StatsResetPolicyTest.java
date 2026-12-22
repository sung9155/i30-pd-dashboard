import com.veloster.carplayhub.StatsResetPolicy;
import com.veloster.i18n.UiText;

public final class StatsResetPolicyTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        // off (12-03: after our reset the stock system_server wrote the file back at 14.7 MB and 43 MB): no path may run it
        check(!StatsResetPolicy.ENABLED,"배터리 통계 자동 정리 is off");
        java.nio.file.Path hub=java.nio.file.Paths.get("apps/hub/src/com/veloster/carplayhub");
        try(java.util.stream.Stream<java.nio.file.Path> files=java.nio.file.Files.walk(java.nio.file.Paths.get("apps"))){
            for(java.nio.file.Path f:(Iterable<java.nio.file.Path>)files.filter(p->p.toString().endsWith(".java")&&!p.endsWith("StatsReset.java"))::iterator){
                String s=new String(java.nio.file.Files.readAllBytes(f),"UTF-8");
                check(!s.contains("StatsReset.schedule(")&&!s.contains("STATS_RESET")&&!s.contains("\"--reset\""),f+" runs or schedules the battery-stats reset");
            }
        }
        String reset=new String(java.nio.file.Files.readAllBytes(hub.resolve("StatsReset.java")),"UTF-8").replace("\r","");
        check(reset.contains("Context app=context.getApplicationContext();\n        if(!StatsResetPolicy.ENABLED){cancel(app);return;}"),"schedule() only cancels while off");
        check(reset.contains("public void onReceive(Context context,Intent intent){\n        if(!StatsResetPolicy.ENABLED)return;"),"a leftover alarm does nothing while off");
        check(!new String(java.nio.file.Files.readAllBytes(hub.resolve("HubActivity.java")),"UTF-8").contains("StatsReset.status("),"no row in My Apps");
        // once a boot, 10 min in (out of the boot rush: 12-01 the 4-min reset meant 53 system_server GC pauses)
        check(StatsResetPolicy.delay(20000)==StatsResetPolicy.AT_MS-20000,"boot broadcast at 20 s: run at 10 min");
        check(StatsResetPolicy.AT_MS==10*60*1000L,"10 min");
        check(StatsResetPolicy.delay(3600000)==StatsResetPolicy.MIN_WAIT_MS,"late (QuickBoot, update): still a short wait");
        check(StatsResetPolicy.due("b1","",false),"first boot runs");
        check(!StatsResetPolicy.due("b1","b1",false),"same boot: once only");
        check(StatsResetPolicy.due("b2","b1",false),"next boot runs again");
        check(!StatsResetPolicy.due("b2","b1",true),"shutting down: never");
        check(StatsResetPolicy.due("","",false),"unreadable boot id: runs");
        // only a big file: the reset itself costs system_server ~44 MB freed and taken back in ~40 GC pauses (11-30, 1.8 KB file)
        check(!StatsResetPolicy.big(1852)&&!StatsResetPolicy.big(256*1024-1),"small file: left alone");
        check(StatsResetPolicy.big(256*1024)&&StatsResetPolicy.big(1052668),"big file (12-01 1.05 MB): reset");
        check(StatsResetPolicy.big(-1),"size unknown: reset as before");
        // the service's reply (the car on 11-30 printed these two lines)
        check(StatsResetPolicy.outcome("Battery stats reset.\nBattery stats written.\n").isEmpty(),"reset");
        check(StatsResetPolicy.outcome("Permission Denial: can't dump BatteryStats from from pid=1, uid=10050 without permission android.permission.DUMP").equals("권한 없음"),"no DUMP");
        check(StatsResetPolicy.outcome(null).equals("서비스 없음"),"no service");
        check(StatsResetPolicy.outcome("").equals("응답 없음"),"empty reply");
        // the row
        check(StatsResetPolicy.size(1214804).equals("1.2 MB")&&StatsResetPolicy.size(1712).equals("1.7 KB")&&StatsResetPolicy.size(-1).equals("?")&&StatsResetPolicy.size(10).equals("10 B"),"sizes");
        // the row in whichever language UiText resolves to (the CI runs in English)
        String row=StatsResetPolicy.status("11-30 10:00","",1214804,1712,false);
        check(row.equals(UiText.t("마지막")+" 11-30 10:00 · 1.2 MB → 1.7 KB · "+UiText.t("정리됨")),row);
        check(StatsResetPolicy.status("12-02 10:00","",1052668,14700000,true).endsWith("1.0 MB → 14.0 MB · "+UiText.t("커짐, 다음 부팅에 다시")),"grew row");
        check(StatsResetPolicy.status("11-30 10:00","권한 없음",1214804,1214804,false).endsWith("· "+UiText.t("권한 없음")),"failure reason shown");
        check(StatsResetPolicy.status(null,"",-1,-1,false).equals(UiText.t("정차 중 부팅 10분 뒤 256 KB가 넘으면 순정 배터리 통계를 비웁니다")),"not yet run");
        check(StatsResetPolicy.status("12-01 10:00",StatsResetPolicy.SMALL,1852,1852,false).equals(UiText.t("마지막")+" 12-01 10:00 · 1.8 KB · "+UiText.t(StatsResetPolicy.SMALL)),"small: size and why");
        // stopped only: GPS fixes 1 Hz (elapsed ms, m/s); moving or unknown → not now
        long[] t=new long[40];float[] v=new float[40];
        for(int i=0;i<40;i++){t[i]=i*1000L;v[i]=0.2f;}
        check(StatsResetPolicy.motion(t,v,35)==StatsResetPolicy.STILL,"35 s of ~0 m/s: stopped");
        check(StatsResetPolicy.motion(t,v,25)==StatsResetPolicy.UNKNOWN,"only 24 s of fixes: unknown");
        check(StatsResetPolicy.motion(t,v,5)==StatsResetPolicy.UNKNOWN&&StatsResetPolicy.motion(t,v,0)==StatsResetPolicy.UNKNOWN,"few or no fixes: unknown");
        v[20]=8.3f;
        check(StatsResetPolicy.motion(t,v,35)==StatsResetPolicy.MOVE,"one fast fix (30 km/h): moving");
        check(StatsResetPolicy.motion(t,v,3)==StatsResetPolicy.STILL||StatsResetPolicy.motion(t,v,3)==StatsResetPolicy.UNKNOWN,"fast fix after the cut is not seen");
        v[20]=0.2f;v[2]=StatsResetPolicy.STILL_MPS;
        check(StatsResetPolicy.motion(t,v,35)==StatsResetPolicy.MOVE,"3 km/h and up: moving");
        // the file grew after the reset (12-02: 1.0 MB → 14.7 MB): remembered, not asked again this boot
        check(StatsResetPolicy.grew(1052668,14700000)&&!StatsResetPolicy.grew(1052668,1052668)&&!StatsResetPolicy.grew(1214804,1712)&&!StatsResetPolicy.grew(-1,500),"grew");
        check(StatsResetPolicy.grew(500000,1000000)&&!StatsResetPolicy.grew(500000,999999),"2x grew, just under 2x (and under 2 MB) not");
        check(StatsResetPolicy.grew(1900000,2*1024*1024+1)&&!StatsResetPolicy.grew(1900000,2*1024*1024),"over 2 MB grew");
        // two grown runs in a row → rest 3 boots; one good run in between starts over
        int st=StatsResetPolicy.streak(0,true);
        check(st==1&&StatsResetPolicy.rest(st)==0,"first grown run: next boot again");
        st=StatsResetPolicy.streak(st,true);
        check(st==2&&StatsResetPolicy.rest(st)==3,"second in a row: rest 3 boots");
        check(StatsResetPolicy.streak(1,false)==0&&StatsResetPolicy.rest(StatsResetPolicy.streak(StatsResetPolicy.streak(1,false),true))==0,"a good run resets the count");
        check(StatsResetPolicy.status("12-03 10:00",StatsResetPolicy.REST,1052668,-1,false).endsWith("· "+UiText.t("커져서 쉬는 중")),"rest row");
        check(StatsResetPolicy.MAX_TRIES*StatsResetPolicy.RETRY_MS==30*60*1000L,"gives up after 30 min");
        check(StatsResetPolicy.status("12-02 10:00",StatsResetPolicy.MOVING,1052668,-1,false).endsWith("· "+UiText.t("주행 중이라 미룸")),"moving row");
        System.out.println("PASS: StatsResetPolicyTest");
    }
}
