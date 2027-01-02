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
        System.out.println("PASS PhoneBugSweepTest");
    }
}
