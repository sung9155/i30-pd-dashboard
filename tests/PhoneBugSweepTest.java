// SPDX-License-Identifier: GPL-3.0-only
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Bugs of 2027-01-02 in the phone app, My Apps and the phone installer that live in Android-only code: checked in the source. */
public final class PhoneBugSweepTest {
    private static final String PH="apps/seconddisplay/src/com/i30pd/seconddisplay/";
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static String src(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),StandardCharsets.UTF_8);}
    public static void main(String[] a)throws Exception{
        // 차 업데이트: 정식 | 테스트 tapped while the other channel's release is being asked for. That answer is dropped and the
        // chosen channel asked; it was kept (and its bundle fetched), and the chosen one not asked for up to 6 h.
        String cu=src(PH+"CarUpdateUi.java");int moved=cu.indexOf("moved=t!=test();if(moved)return;");
        check(moved>0&&moved<cu.indexOf("rel=got=r;"),"the other channel's answer is dropped before it is kept");
        check(cu.contains("if(moved)a.runOnUiThread("),"the chosen channel is asked");
        // 바로가기 버튼: one window's "show" must not take away the timer that brings the button back after the other was killed.
        String qe=src("apps/hub/src/com/veloster/carplayhub/QuickEntryService.java");int on=qe.indexOf("if(dash)dashUntil=0;else hiddenUntil=0;");
        check(on>0&&!qe.substring(on,qe.indexOf('\n',on)).contains("removeCallbacks"),"show keeps the come-back timer");
        // 설치 앱: unfolding or split screen changes smallestScreenSize; undeclared, the screen was made again mid-install.
        check(src("i30pd_port/installer/android/AndroidManifest.xml").contains("|smallestScreenSize|"),"the installer's screen stays through a fold");
        // 사용 화면 가져오기: a file app may give no stream (null) or throw a SecurityException: 읽기 실패, not a crash.
        String ma=src(PH+"MainActivity.java");int im=ma.indexOf("openInputStream(data.getData())");String rd=ma.substring(im,ma.indexOf("읽기 실패",im));
        check(rd.contains("if(in==null)throw")&&rd.contains("catch(IOException|RuntimeException e)"),"a file that cannot be read");
        // 주행 리포트: the list is replaced by a rename over the old file, never deleted first.
        String dl=src(PH+"DriveLog.java");int rw=dl.indexOf("private boolean rewrite(");
        check(dl.substring(rw,dl.indexOf("public synchronized Trip car(",rw)).contains("if(!place(tmp,f))return false;"),"trips.jsonl replaced in place");
        System.out.println("PASS PhoneBugSweepTest");
    }
}
