import com.i30pd.seconddisplay.Draft;
import com.veloster.vehicle.FloatSettings;
import com.veloster.vehicle.SoundSettings;
import java.util.HashMap;
import java.util.Map;

/** 소리 · 플로팅 draft = the phone's changes only, over the car's values now (owner 12-10: the screen opened before the car's
 *  values came, or the car changed a setting itself, showed changes nobody made and 차로 보내기 sent the car's old values back). */
public final class DraftTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    private static SoundSettings.Row f(String k){return FloatSettings.row(k);}
    public static void main(String[] a){
        Draft d=new Draft(FloatSettings.ROWS,true);
        Map<String,Object> cfg=new HashMap<String,Object>();   // opened before the car's values came: the defaults
        check(d.changed(cfg).isEmpty(),"nothing changed at the start");
        cfg.put("float_shape",2);cfg.put("float_size",2);cfg.put("float_alpha",0);cfg.put("float_hide_button",false);   // the car's values arrive
        check(d.changed(cfg).isEmpty(),"the car's values arriving are not phone changes");
        check(SoundSettings.get(d.view(cfg),f("float_shape"))==2&&SoundSettings.get(d.view(cfg),f("float_size"))==2,"the screen shows the car's values");

        check(d.put(cfg,f("float_shape"),3),"a change");
        check(d.changed(cfg).size()==1&&d.changed(cfg).get(0).key.equals("float_shape"),"one change: 모양");
        cfg.put("float_size",3);   // changed on the car itself
        check(d.changed(cfg).size()==1,"the car's own change is not a phone change");
        check(SoundSettings.get(d.view(cfg),f("float_size"))==3&&SoundSettings.get(d.view(cfg),f("float_shape"))==3,"view: the car's size, the phone's shape");
        check(d.put(cfg,f("float_size"),3)&&d.changed(cfg).size()==1,"setting what the car has is no change");
        cfg.put("float_shape",3);   // the car took it
        check(d.changed(cfg).isEmpty()&&d.isEmpty(),"taken by the car: gone");

        check(d.put(cfg,f("float_alpha"),2)&&!d.prune(cfg),"kept until the car has it");
        check(d.put(cfg,f("float_alpha"),0)&&d.isEmpty(),"back to the car's value: no change");

        // the owner's rule: never the window off with 내 앱's button hidden
        check(d.put(cfg,f("float_hide_button"),1),"hidden with the window on");
        check(!d.put(cfg,f("float_shape"),0)&&SoundSettings.get(d.view(cfg),f("float_hide_button"))==0,"off brings the button back");
        check(!d.put(cfg,f("float_hide_button"),1)&&SoundSettings.get(d.view(cfg),f("float_hide_button"))==0,"hidden with the window off: refused");

        // kept as text: a change made without the car is there next start
        Draft k=new Draft(FloatSettings.ROWS,true);k.put(new HashMap<String,Object>(),f("float_count"),6);
        Draft back=new Draft(FloatSettings.ROWS,true);back.load(k.save()+"nope=1\nfloat_size=x\n=3\n");
        check(back.changed(new HashMap<String,Object>()).size()==1&&SoundSettings.get(back.view(new HashMap<String,Object>()),f("float_count"))==6,"saved and loaded, junk skipped");
        back.load(null);check(back.isEmpty(),"nothing saved");

        // 소리: the same
        SoundSettings.Row[] snd=new SoundSettings.Row[SoundSettings.ENGINE.length+SoundSettings.FX.length];
        System.arraycopy(SoundSettings.ENGINE,0,snd,0,SoundSettings.ENGINE.length);System.arraycopy(SoundSettings.FX,0,snd,SoundSettings.ENGINE.length,SoundSettings.FX.length);
        Draft s=new Draft(snd,false);Map<String,Object> car=new HashMap<String,Object>();
        SoundSettings.Row vol=SoundSettings.row("engine_sound_volume");
        check(s.changed(car).isEmpty(),"소리: nothing at the start");car.put(vol.key,40);
        check(s.changed(car).isEmpty()&&SoundSettings.get(s.view(car),vol)==40,"소리: the car's value shows");
        s.put(car,vol,50);check(s.changed(car).size()==1,"소리: one change");
        car.put(vol.key,50);check(s.changed(car).isEmpty(),"소리: taken");
        // an engine an older car does not have: both it and its 소리 종류 taken back, the rest stays (SoundSheet.carChanged)
        SoundSettings.Row[] syn=com.veloster.vehicle.SynthSet.ROWS;Draft q=new Draft(syn,false);car.clear();q.put(car,SoundSettings.row("engine_sound_kind"),2);q.put(car,SoundSettings.row("engine_sound_b"),9);q.put(car,SoundSettings.row("engine_sound_a_view"),1);
        check(q.drop("engine_sound_b","engine_sound_kind")&&q.changed(car).size()==1&&!q.drop("engine_sound_b"),"taken back: "+q.save());
        System.out.println("DraftTest PASS");
    }
}
