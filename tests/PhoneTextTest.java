import com.veloster.i18n.UiText;
import com.veloster.vehicle.PhoneText;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 폰 앱 번역 (review 2 보통 8): in English, every Korean text the phone app shows (its string literals, menus, settings,
 *  toasts, game words) comes out with no Korean left through PhoneText.tr, the split the screens use. */
public final class PhoneTextTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    static boolean korean(String s){for(char c:s.toCharArray())if(c>=0xac00&&c<=0xd7a3)return true;return false;}
    /** The source without comments, its strings and chars kept whole (the "https://" in a literal is not a comment: cutting
     *  there turned the quotes after it inside out, and the scan missed the texts below it). */
    static String code(String src){
        Matcher m=Pattern.compile("(?s)(\"(?:[^\"\\\\\\n]|\\\\.)*\"|'(?:[^'\\\\\\n]|\\\\.)*')|/\\*.*?\\*/|//[^\\n]*").matcher(src);
        StringBuffer b=new StringBuffer();
        while(m.find())m.appendReplacement(b,m.group(1)!=null?Matcher.quoteReplacement(m.group(1)):"");
        return m.appendTail(b).toString();
    }
    public static void main(String[] a)throws Exception{
        UiText.configure("en","en");
        check(PhoneText.tr("## 연결 · 기록").equals("## Connection · Records"),"heading split: "+PhoneText.tr("## 연결 · 기록"));
        check(PhoneText.tr("낮·밤 전환: 항상 밤").equals("Day / night: Always night"),"name: value");
        check(PhoneText.tr("3. 레이스").startsWith("3. "),"a number word kept");
        for(String r:new String[]{"재생 1×","재생 2×","재생 4×"})check(PhoneText.tr(r).startsWith("Replay "),"a drive replay, not the DPF's Regens: "+PhoneText.tr(r));
        check(PhoneText.tr("12-07 14:41 · 1분 15초 · 397 KB").equals("12-07 14:41 · 1 min 15 s · 397 KB"),"drive list time: "+PhoneText.tr("12-07 14:41 · 1분 15초 · 397 KB"));
        UiText.configure("ko","en");check(PhoneText.tr("낮·밤 전환: 항상 밤").equals("낮·밤 전환: 항상 밤"),"Korean: unchanged");UiText.configure("en","en");
        // one word, two meanings (2026-12-08: the 주행 page showed the taxi lamp's "Hired"): the page names read as pages, and a
        // the taxi lamp has its own key ("주행 / Taxi hired", Korean "주행")
        String[] want={"Drive","Performance","Status","Report","Telemetry","HUD Drive","HUD Cruise"};
        Matcher nm=Pattern.compile("NAMES=\\{([^}]*)\\}").matcher(new String(Files.readAllBytes(new File("apps/seconddisplay/src/com/veloster/vehicle/PhonePage.java").toPath()),StandardCharsets.UTF_8));
        check(nm.find(),"PhonePage.NAMES");String[] names=nm.group(1).replace(String.valueOf((char)34),"").split(",");
        check(names.length==want.length,"page names: "+nm.group(1));
        for(int i=0;i<want.length;i++)check(PhoneText.tr(names[i].trim()).equals(want[i]),"page name "+names[i]+" -> "+PhoneText.tr(names[i].trim()));
        check(UiText.t("주행 / Taxi hired").equals("Hired"),"the taxi lamp keeps its own key");   // TaxiCluster
        UiText.configure("ko","en");check(UiText.t("주행 / Taxi hired").equals("주행"),"the taxi lamp in Korean");UiText.configure("en","en");
        Pattern lit=Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");List<String> bad=new ArrayList<String>();int n=0;
        for(String dir:new String[]{"apps/seconddisplay/src/com/i30pd/seconddisplay","apps/seconddisplay/src/com/veloster/vehicle"})
            for(File f:new File(dir).listFiles()){if(!f.getName().endsWith(".java"))continue;
                String src=code(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
                Matcher m=lit.matcher(src);
                while(m.find()){String s=m.group(1).replace("\\n","\n");if(!korean(s))continue;
                    n++;String t;
                    if(s.contains("%")){   // a format string: translated whole (tr before format), else its result by parts, numbers in
                        if(!UiText.t(s).equals(s))continue;
                        t=PhoneText.tr(s.replaceAll("%(\\d+\\$)?[-+,0 #]*\\d*(\\.\\d+)?[dfsx]","12").replace("%%","%").trim());}
                    else t=PhoneText.tr(s.trim());
                    if(korean(t))bad.add(f.getName()+": "+s+" -> "+t);}}
        // a Korean literal joined to a value inside t() / panel(): UiText.t looks the whole text up, so "타이어 · "+unit never translates
        Pattern join=Pattern.compile("(?:\\bt\\(|\\bpanel\\(c,[^\"(]*?)\\s*\"[^\"]*[\\uac00-\\ud7a3][^\"]*\"\\s*\\+");
        for(String dir:new String[]{"apps/seconddisplay/src/com/i30pd/seconddisplay","apps/seconddisplay/src/com/veloster/vehicle"})
            for(File f:new File(dir).listFiles()){if(!f.getName().endsWith(".java"))continue;
                Matcher m=join.matcher(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
                while(m.find())bad.add(f.getName()+": joined before lookup: "+m.group());}
        // what the car sends back finished, numbers in (RemoteEdits, BtInstall): not among the phone's own literals
        check(PhoneText.tr("계기판(1,000 km)보다 큼: 2,000 km").equals("More than the dashboard (1,000 km): 2,000 km"),PhoneText.tr("계기판(1,000 km)보다 큼: 2,000 km"));
        for(String s:new String[]{"거부 · 계기판(1,000 km)보다 큼: 2,000 km","엔진오일 · 필터: 계기판(1,000 km)보다 큼: 2,000 km","시험 창구 · 설치 건너뜀 (서명 다름)"})
            if(korean(PhoneText.tr(s)))bad.add("car: "+s+" -> "+PhoneText.tr(s));
        check(bad.isEmpty(),bad.size()+" of "+n+" phone texts keep Korean in English (add them to translations/en.json):\n"+String.join("\n",bad));
        System.out.println("PASS PhoneTextTest: "+n+" phone texts in English");
    }
}
