import com.i30pd.seconddisplay.ScreenRule;

/** The phone's screen and what runs behind it (2026-12-26 review): ScreenRule's decisions, and by the source that the
 *  Android parts, which no host test runs, ask them. */
public final class PhoneScreenTest {
    static final java.util.List<String> BAD=new java.util.ArrayList<String>();
    static void check(boolean b,String s){if(!b)BAD.add(s);}
    static String src(String f)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/seconddisplay/"+f)),"UTF-8").replace("\r","");}
    /** The source from a to the next b. */
    static String part(String s,String a,String b){int i=s.indexOf(a);if(i<0)return "";int j=s.indexOf(b,i+a.length());return s.substring(i,j<0?s.length():j);}
    public static void main(String[] x)throws Exception{
        long k=ScreenRule.KEEP_MS;
        check(ScreenRule.on(true,false,10*k),"driving: on");
        check(ScreenRule.on(false,true,10*k),"a replay running: on");
        check(ScreenRule.on(false,false,k-1),"5 min after: still on");
        check(!ScreenRule.on(false,false,k),"paused or no car for 5 min: may sleep");
        check(!ScreenRule.held(false,false,true)&&ScreenRule.held(true,false,true)&&ScreenRule.held(false,true,true),"held: paused, dragged");
        check(ScreenRule.held(false,false,false),"held: behind another app");

        String p="src/com/i30pd/seconddisplay/",m=src(p+"MainActivity.java"),b=src(p+"Board.java"),s=src(p+"SettingsScreen.java"),snd=src(p+"SoundSheet.java");
        String keep=part(m,"void keepOn(){","clearFlags");
        check(keep.contains("prefs.getBoolean(\"keep_on\",true)&&ScreenRule.on(link!=null,playing,")&&keep.contains("playing=replayFile!=null&&!replayPaused")&&!keep.contains("lastAt"),"keepOn: a paused replay (fed again each 0.5 s: lastAt) does not hold the screen");
        check(m.contains("if(record)carAt=now;"),"the car's lines count, a replay's do not");
        check(part(m,"private boolean play(File f)","finally{r.close();}").contains("if(ScreenRule.held(")&&part(m,"void demo(){","void stopReplay()").contains("held=ScreenRule.held("),"replay and demo hold behind another app");
        check(src("src/com/veloster/car3d/PhoneCar.java").contains("view.setKeepScreenOn(false);"),"내 차 3D: the setting decides, not CarView");
        check(part(b,"private boolean carWanted(){","}").contains("a.screen.open()"),"내 차 3D stops under 설정");
        check(part(s,"void show(int g){","\n    }").contains("a.board.carCovered();")&&part(s,"boolean back(){","\n    }").contains("a.board.carCovered();"),"설정 opens and closes: 내 차 3D told");
        check(part(snd,"private void play(final Thread me){","Map<String,Object> voice()").contains("player==me&&a.front")&&part(snd,"void preview(){","private void start()").contains("if(!a.front){dl.dismiss();return;}"),"미리듣기 직접 ends with the screen off");
        String tile=part(m,"void tileDialog(","private static void num(");
        check(tile.contains("setOnDismissListener")&&tile.contains("if(!kept[0]){ts.remove(t);")&&tile.contains("kept[0]=true;if(t.key"),"칸 추가 closed by back: no empty tile");
        check(part(src("AndroidManifest.xml"),"seconddisplay.MainActivity","</activity>").contains("android.window.PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY\" android:value=\"true\""),"화면 방향 on large screens (Android 16)");
        if(!BAD.isEmpty())throw new AssertionError(BAD.size()+" failed: "+BAD);
        System.out.println("PASS PhoneScreenTest");
    }
}
