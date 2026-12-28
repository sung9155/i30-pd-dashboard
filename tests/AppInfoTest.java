import com.veloster.vehicle.AppInfo;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** 앱 정보 · 라이선스 (AppInfo): the MIT text is LICENSE-MIT.txt as written, LICENSE is the FSF's GPLv3 text, both say GPL-3.0-only from this version, both apps show the original and the fork, each app lists
 *  only what its APK carries (fonts and dexlib2 on the car only, the phone's own art / lyrics lines), English has no Korean. */
public final class AppInfoTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static String all(List<String[]> l){StringBuilder b=new StringBuilder();for(String[] x:l)b.append(x[0]).append(' ').append(x[1]).append('\n');return b.toString();}
    static boolean korean(String s){for(char c:s.toCharArray())if(c>=0xac00&&c<=0xd7a3)return true;return false;}

    public static void main(String[] a)throws Exception{
        String lic=new String(Files.readAllBytes(new File("LICENSE-MIT.txt").toPath()),StandardCharsets.UTF_8).replace("\r\n","\n").split("\n---\n")[0].trim();   // below the line: what MIT does not cover (the 3D car models)
        check(AppInfo.MIT.equals(lic),"AppInfo.MIT is LICENSE-MIT.txt as written");
        byte[] gpl=new String(Files.readAllBytes(new File("LICENSE").toPath()),StandardCharsets.UTF_8).replace("\r\n","\n").getBytes(StandardCharsets.UTF_8);
        check(new java.math.BigInteger(1,java.security.MessageDigest.getInstance("SHA-256").digest(gpl)).toString(16).equals("3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986"),"LICENSE is gnu.org's gpl-3.0.txt");
        check(gpl.length<com.veloster.vehicle.Changes.LIMIT&&AppInfo.flow(new String(gpl,StandardCharsets.UTF_8)).contains("You may convey verbatim copies of the Program's source code as you receive it"),"the GPL window shows it whole");
        String build=new String(Files.readAllBytes(new File("scripts/build.py").toPath()),StandardCharsets.UTF_8);
        check(build.contains("assets/licenses/")&&AppInfo.GPL.equals("licenses/LICENSE.txt"),"the APKs carry it where the window reads it");
        String car=all(AppInfo.lines(false,true,"i30 계기판 v1")),phone=all(AppInfo.lines(true,true,"i30 보조화면 0.28"));
        for(String s:new String[]{car,phone}){
            check(s.contains(AppInfo.ORIGINAL)&&s.contains(AppInfo.FORK)&&s.contains("Permission is hereby granted"),"original, fork and the MIT text");
            check(s.contains("GPL-3.0 전용")&&s.contains("이전 버전은 MIT 그대로")&&s.contains("보증 없음"),"GPL-3.0-only from this version on, no warranty");
            check(s.contains("CC BY 4.0")&&s.contains("GPL이 아니라 ODbL 1.0 · CircuitData · WindingData")&&s.contains("opendbc")&&s.contains("CC BY-SA 4.0"),"model, map, signal sources");
            check(s.contains("iTunes Search API")&&s.contains("LRCLIB"),"art and lyrics sources");}
        check(car.contains("SIL OFL 1.1")&&car.contains("BSD 3-Clause")&&car.contains("Apache License 2.0"),"the car's fonts and navi patch libraries");
        check(!phone.contains("OFL")&&!phone.contains("dexlib2")&&!phone.contains("Guava"),"no fonts or dexlib2 in the phone APK");
        check(phone.contains("Apple iTunes Search API · 아트")&&car.contains("폰 앱이 LRCLIB"),"each app's own art / lyrics line");
        for(String[] x:AppInfo.lines(true,true,"a"))if(x[0].equals("x"))check(x[1].replaceAll("\\s+"," ").equals(AppInfo.MIT.replaceAll("\\s+"," "))&&x[1].contains("contributors\nCopyright")&&!x[1].contains("copy\nof"),"the shown text: LICENSE's words, its copyright lines apart");
        check(car.startsWith("n i30 계기판 v1\n"),"the app and its version first");
        for(boolean p:new boolean[]{false,true})for(String[] x:AppInfo.lines(p,false,"App 1"))check(!korean(x[1]),"English without Korean: "+x[1]);
        System.out.println("AppInfoTest PASS");
    }
}
