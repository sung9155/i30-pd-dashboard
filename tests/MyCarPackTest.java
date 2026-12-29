import com.veloster.vehicle.EngineSamplePack;
import com.veloster.vehicle.LoopEngine;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.SoundSettings;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** 4기통 터보 · 내 차 녹음 (item 393, owner 12-22 "녹음은 하되 공개는 안 함"): engine 18 plays a pack from the head unit's
 *  storage. Without that pack nothing changes (the sheet, the saved engines 0..17, the phone's list); with it the sheet shows
 *  it last; the pack is EngineSamplePack's folder format, which LoopEngine reads, and a broken one is refused (the synth plays). */
public final class MyCarPackTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    /** The clamp VehicleDash used before item 393. */
    private static int before(int saved){return Math.max(0,Math.min(SettingsLayout.SOUND_ENGINES.length-1,saved%SettingsLayout.SOUND_ENGINES.length));}
    private static String src(String f)throws IOException{return new String(Files.readAllBytes(Paths.get(f)),StandardCharsets.UTF_8);}
    public static void main(String[] a)throws Exception{com.veloster.vehicle.SettingsLayout.TRIAL_SOUNDS=true;   // the sounds on trial too, on either branch
        int n=SettingsLayout.SOUND_ENGINES.length;
        // no pack: as before
        SettingsLayout.soundMyCar=false;
        check(n==18&&SettingsLayout.SOUND_MYCAR==n&&SettingsLayout.engines()==n+1&&SettingsLayout.engineAt(n-1)==n-1&&SettingsLayout.engineAt(n)==SettingsLayout.SOUND_CALM,"no pack: 18 engines and 차분한 순정+ in the sheet");
        for(int s=-40;s<=60;s++)check(SettingsLayout.engine(s)==(s==SettingsLayout.SOUND_CALM||SettingsLayout.user(s)?s:before(s)),"no pack: saved "+s+" reads as before");
        for(int i=0;i<n;i++)check(SettingsLayout.engineName(i).equals(SettingsLayout.SOUND_ENGINES[i])&&SettingsLayout.hasTurbo(i)==SettingsLayout.SOUND_HAS_TURBO[i],"names and turbo rows of 0..17 unchanged");
        check(SoundSettings.row("engine_sound_engine").names.length==n+1+SettingsLayout.USER_NAMES.length&&!SoundSettings.row("engine_sound_engine").ok(18)&&SoundSettings.row("engine_sound_engine").clamp(18)==18&&SoundSettings.row("engine_sound_engine").index(18)<0&&SoundSettings.row("engine_sound_engine").ok(19),"the phone's list: 0..17 and 19; the car's 18 reads as itself, never sent");
        // the pack there: last in the sheet, its own name, a turbo engine
        SettingsLayout.soundMyCar=true;
        check(SettingsLayout.engines()==n+2&&SettingsLayout.engine(18)==18&&SettingsLayout.engine(17)==17&&SettingsLayout.engine(20)==20&&SettingsLayout.engine(24)==24&&SettingsLayout.engine(25)==before(25)&&SettingsLayout.engineAt(18)==18&&SettingsLayout.engineAt(19)==19,"pack: 20 engines, 18 kept");
        check(SettingsLayout.engineName(18).equals("내 차 녹음")&&SettingsLayout.hasTurbo(18),"pack: name, turbo rows");
        SettingsLayout.soundMyCar=false;   // its tile: SoundPaneTest
        // the pack format: a copy of the built-in loops in a folder plays; a changed PCM is refused
        Path dir=Files.createTempDirectory("mycar");
        try{
            File assets=new File("apps/dashboard/assets/engineloops");
            for(File f:assets.listFiles())Files.copy(f.toPath(),dir.resolve(f.getName()));
            check(EngineSamplePack.installed(dir.toFile()),"a folder with bank.properties counts as there");
            LoopEngine L=LoopEngine.open(EngineSamplePack.in(dir.toFile()));double e=0;
            for(int i=0;i<11025;i++){double x=L.next(1500,.3);e+=x*x;}
            check(e>1,"the folder pack plays ("+e+")");
            File pcm=null;for(File f:dir.toFile().listFiles())if(f.getName().endsWith(".pcm")){pcm=f;break;}
            byte[] b=Files.readAllBytes(pcm.toPath());b[100]^=1;Files.write(pcm.toPath(),b);
            boolean refused=false;try{LoopEngine.open(EngineSamplePack.in(dir.toFile()));}catch(IOException x){refused=true;}
            check(refused,"a changed PCM is refused (SHA-256), so EngineSound plays the synth");
        }finally{for(File f:dir.toFile().listFiles())f.delete();dir.toFile().delete();}
        // never in the repo, the APK or a release; read from the head unit's storage
        String s=src("shared/src/com/veloster/vehicle/EngineSound.java"),g=src(".gitignore");
        check(s.contains("MYCAR_DIR=\"i30dashboard/engine_mycar\"")&&s.contains("getExternalStorageDirectory(),MYCAR_DIR"),"pack on the storage, i30dashboard/engine_mycar");
        check(g.contains("engine_mycar/")&&g.contains("engine_rec/"),".gitignore keeps the pack and the recording out");
        check(!new File("apps/dashboard/assets/engine_mycar").exists(),"no pack in the APK's assets");
        System.out.println("MyCarPackTest: "+checks+" checks");
    }
}
