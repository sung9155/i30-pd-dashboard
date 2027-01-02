import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.SpeedChime;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** 설정 3단계 (owner 12-10, car_settings_audit): the sound sheet (a grid, a tap plays and picks, 완료 closes) instead of
 *  stepping through 25 sounds (엔진 사운드 has its own layout: SoundPaneTest); short choices side by side; 켬 / 끔 as a switch. */
public final class SettingsSheetTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static String src(String f)throws Exception{return new String(Files.readAllBytes(Paths.get("shared/src/com/veloster/vehicle/"+f)),StandardCharsets.UTF_8);}
    public static void main(String[] a)throws Exception{
        int S=SettingsLayout.SPICK;
        int[] lens={SettingsLayout.BEEP_SOUNDS.length,SettingsLayout.BEEP_SOUNDS.length+1,SettingsLayout.BEEP_SOUNDS.length+1,SettingsLayout.BEEP_SOUNDS.length+1,SpeedChime.NAMES.length,SettingsLayout.DOWN_SCOPES.length,SettingsLayout.CRUISE_MARKS.length,SettingsLayout.LANE_BESIDE+1,SettingsLayout.GEAR_LANGS.length+1};
        for(int t=0;t<lens.length;t++){SettingsLayout.spick=t;
            check(SettingsLayout.spickCount(t)==lens[t]&&SettingsLayout.count(S)==lens[t]+1,"sheet "+t+": every sound, then 완료");
            float w=SettingsLayout.itemW(S),h=SettingsLayout.itemH(S);
            check(h>=40&&w>=120,"sheet "+t+" tiles big enough to tap ("+w+" x "+h+")");
            for(int i=0;i<SettingsLayout.count(S);i++){float l=SettingsLayout.left(S,i),tp=SettingsLayout.top(S,i);
                check(l>=SettingsLayout.PANE_L&&l+w<=SettingsLayout.PANE_R+0.01f&&tp>=SettingsLayout.TOP+SettingsLayout.TITLE_H&&tp+h<=SettingsLayout.BOTTOM+0.01f,"sheet "+t+" tile "+i+" inside the pane, under its title");
                check(SettingsLayout.item(S,l+w/2,tp+h/2)==i,"sheet "+t+" tile "+i+" hits itself");}}
        SettingsLayout.spick=-1;
        String v=src("VehicleDash.java"),r=src("PitRenderer.java");
        // a tap on the name never steps: it opens the sheet
        check(!v.contains("beepSound=(beepSound+1)")&&!v.contains("SpeedChime.sound=(SpeedChime.sound+1)")&&!v.contains("soundEngine=(soundEngine+1)")&&!v.contains("downSounds[dk]+1>="),"알림음 종류 · 맞춤 소리 · 차임 소리 · 엔진: no stepping");
        for(String k:new String[]{"SPK_BEEP","SPK_CHIME","SPK_SCOPE","SPK_DOWN1+i-SettingsLayout.FX_DOWN1"})check(v.contains("soundCell(SettingsLayout."+k+",cz,e)"),"a cell of "+k);
        check(v.contains("if(z==3){SettingsLayout.spick=t;return;}"),"the name between ‹ and › opens the sheet (owner 12-25: ‹ › go through the sounds in place)");
        check(v.contains("if(i>=SettingsLayout.spickCount(t))SettingsLayout.spick=-1;"),"완료 closes the sheet");
        check(v.contains("private void closeSettingsNow(){")&&v.substring(v.indexOf("private void closeSettingsNow(){")).split("\n")[0].contains("SettingsLayout.spick=-1"),"closing 설정 closes the sheet");
        check(v.contains("SettingsLayout.spick<0&&SettingsLayout.scrolls(settingsCat)"),"a drag on the sheet does not scroll the pane under it");
        // a tap on a sound plays it with the same channel and volume as before
        check(v.contains("beepSound=i;e.putInt(\"shift_beep_sound\",beepSound);beep.play(")&&v.contains("SpeedChime.sound=i;e.putInt(\"speed_chime_sound\",i);beep.playChime("),"a sound plays when picked, same keys");
        check(SettingsLayout.SOUND_PLACES.length==2&&SettingsLayout.place(-1)==3&&SettingsLayout.place(1)==3&&SettingsLayout.place(2)==3&&SettingsLayout.place(0)==0
            &&SettingsLayout.placeIndex(3)==0&&SettingsLayout.placeIndex(0)==1,"자동 · 앞, 자동 by default, a saved 전체 · 뒤 reads as 자동");
        check(SettingsLayout.route(4)==0&&SettingsLayout.route(3)==3,"the old 음악과 섞기 (4) reads as 기본");
        // 저음 (owner 12-22): − / + over BASS_HZ, the default the sound as it was, a Hz between two steps shown as it is
        {int[] hz=SettingsLayout.BASS_HZ;check(hz.length==SettingsLayout.BASS_NAMES.length&&SettingsLayout.bassName(SettingsLayout.BASS_DEFAULT).equals("0")&&SettingsLayout.BASS_DEFAULT==150,"저음 0 = 150 Hz, as before");
            check(SettingsLayout.bassName(90).equals("+4")&&SettingsLayout.bassName(30).equals("+7")&&SettingsLayout.bassName(100).equals("100 Hz"),"the owner's 90, a saved 30, a Hz of no step");
            int z=hz[0];check(SettingsLayout.bassStep(z,1)==z,"the least stays");for(int k=1;k<hz.length;k++){check(SettingsLayout.bassStep(z,2)==hz[k]&&SettingsLayout.bassStep(hz[k],1)==z,"one step each way");z=hz[k];}
            check(SettingsLayout.bassStep(z,2)==z&&SettingsLayout.bassStep(z,0)==150&&SettingsLayout.bassStep(100,2)==90&&SettingsLayout.bassStep(100,1)==105&&SettingsLayout.bassStep(0,1)==30&&SettingsLayout.bassStep(0,2)==0,"the ends, 기본값, from between");
            check(SettingsLayout.bassIndex(150)==3&&SettingsLayout.bassIndex(90)==7&&hz[SettingsLayout.bassIndex(100)]>=90&&hz[SettingsLayout.bassIndex(100)]<=105,"저음's place on its bar, the nearest for a Hz between two");}
        check(SettingsLayout.row(SettingsLayout.LANG,3)==3,"plain panes: the place is the row");
        // short choices side by side: each cell hits itself, clear of the name
        for(int n=2;n<=4;n++){check(SettingsLayout.segL(n,0)>=SettingsLayout.PANE_L+240,n+" cells leave the name room");
            for(int k=0;k<n;k++)check(SettingsLayout.segHit(SettingsLayout.segL(n,k)+SettingsLayout.SEG_W/2,n)==k,n+" cells: cell "+k);
            check(SettingsLayout.segHit(SettingsLayout.segL(n,0)-2,n)==-1,n+" cells: the name is no cell");}
        check(SettingsLayout.SEG_H>=32,"cells big enough to tap");
        // 켬 / 끔 is a switch, the frame only for a chosen tile; the floating column too
        check(r.contains("if(sw<0&&!noSw&&(grid==null||SettingsLayout.ends(cat,i)==0)&&(\"켬\".equals(value)||\"끔\".equals(value)))")&&r.contains("if(sw>=0||seg!=null||grid!=null&&SettingsLayout.ends(cat,i)!=0)sel=false;"),"켬 / 끔 rows draw a switch, no frame");
        check(!r.contains("UiText.t(\"플로팅\")+\"  \"+UiText.t(")&&!r.contains("UiText.t(\"음악 띠\")+\"  \"+UiText.t(")&&!r.contains("UiText.t(\"계기판 따라\")+\"  \"+UiText.t("),"floating: name and a switch, not '이름 켬'");
        // drawing allocates nothing new (ENGINE_UI_RULES 3-4): the switch reuses its RectF
        String sw=r.substring(r.indexOf("private void drawSwitch("),r.indexOf("private void stepButton("));
        check(!sw.contains("new "),"switch, choices and the floating switch allocate nothing");
        System.out.println("PASS "+checks+" settings sheet checks");
    }
}
