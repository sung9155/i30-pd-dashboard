import com.i30pd.seconddisplay.Edits;
import com.i30pd.seconddisplay.Frame;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.RemoteEdits;
import java.util.List;

/** 폰에서 편집 → 차 (Edits ↔ RemoteEdits through Frame): edits made away wait as 보낼 것 and survive a restart; on a
 *  connection nothing goes before the car's values; the newer edit of an item replaces the waiting one; a setting waits
 *  while driving and is applied when the car stops; the car's later change wins; a refusal comes back with its reason. */
public final class EditsTest {
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] a){
        RemoteEditsTest.Car car=new RemoteEditsTest.Car();car.speed=50;
        Edits e=new Edits();Frame f=new Frame();
        // away from the car
        e.maint(MaintItems.Id.OIL,51000,20261201,-1,-1,0,1000);
        e.maint(MaintItems.Id.OIL,51500,20261202,-1,-1,0,1100);   // typed again: replaces
        e.maint(MaintItems.Id.AIR,60000,0,-1,-1,0,1200);           // above the odometer: the car refuses it
        e.setting("theme","red",1300);
        check(e.pending.size()==3,"three waiting (the newer oil replaced the older)");
        Edits back=new Edits();back.load(e.save());check(back.pending.size()==3&&back.pending.get(0).line.equals(e.pending.get(0).line),"kept across a restart");
        e=back;
        check(e.due().isEmpty(),"connected but no car values yet: nothing goes");
        // the car's values first
        check(f.feed(""+RemoteEdits.line(car,CarOutlet.SYNC))==false&&f.kind==Frame.MAINT,"the maint line parsed");
        e.car(f.maint);check(e.odo()==52000,"the car's odometer");
        List<String> out=e.due();check(out.size()==3&&e.due().isEmpty(),"then each once");
        for(String l:out){String ack=RemoteEdits.edit(l,car);if(ack!=null){f.feed(ack);check(f.kind==Frame.ACK,"ack parsed");e.ack(f.ack);}}
        check(MaintItems.load(car.store(),MaintItems.Id.OIL).km==51500,"the newer oil edit saved");
        check(e.pending.size()==1&&e.pending.get(0).waiting,"the theme waits (driving)");
        check(e.results.get(0).startsWith("theme")&&e.results.get(1).contains("거부")&&e.results.get(1).contains("계기판"),"results: "+e.results);
        // the link drops, comes back: the waiting one goes again; the car stops and applies it
        check(e.offline()==0&&e.due().isEmpty(),"away again: nothing, and the one the car holds is no failed send");
        f.feed(RemoteEdits.line(car,CarOutlet.SYNC));e.car(f.maint);out=e.due();check(out.size()==1,"the waiting theme again");
        String ack=RemoteEdits.edit(out.get(0),car);f.feed(ack);e.ack(f.ack);
        car.speed=0;for(String l:RemoteEdits.tick(car)){f.feed(l);e.ack(f.ack);}
        check(e.pending.isEmpty()&&"red".equals(car.prefs.get("theme"))&&e.results.get(0).contains("적용됨"),"applied when stopped: "+e.results);
        // owner 12-10: the link drops before the car answers: that send is not shown as sent (보내기 실패), it goes again
        Edits cut=new Edits();cut.setting("theme","blue",1);cut.car(f.maint);check(cut.due().size()==1&&cut.offline()==1,"a send cut before its answer: 보내기 실패");
        check(cut.due().isEmpty()&&cut.pending.size()==1,"kept, waiting for the next connection");
        // the car changed it later: its value stays, one line says so
        car.at.put("clock_12h",5000L);e.setting("clock_12h",true,4000);
        f.feed(RemoteEdits.line(car,CarOutlet.SYNC));e.car(f.maint);
        for(String l:e.due()){f.feed(RemoteEdits.edit(l,car));e.ack(f.ack);}
        check(e.pending.isEmpty()&&e.results.get(0).contains("차 값 유지"),"car later: "+e.results.get(0));
        check(e.carRec(MaintItems.Id.OIL).km==51500,"the car's record as the phone shows it");
        {Edits w=new Edits();w.setting("tacho_style",3,1000,"화면 모습");w.setting("eco_coins",true,1000,"에코 보기");w.setting("theme","red",1000);
         check(Integer.valueOf(3).equals(w.waiting("tacho_style"))&&Boolean.TRUE.equals(w.waiting("eco_coins"))&&"red".equals(w.waiting("theme"))&&w.waiting("retro_style")==null,"a waiting look's value (넘긴 하위 페이지)");
         w.setting("tacho_style",4,2000,"화면 모습");check(Integer.valueOf(4).equals(w.waiting("tacho_style")),"the newer pick");}
        {car.speed=0;car.prefs.put("theme","red");Edits u=new Edits();u.car(f.maint);   // 되돌리기 (B2): the car's value before, kept once applied, sent back
         u.setting("theme","navy",9000,"테마");u.before(u.pending.get(0),car.prefs.get("theme"));
         for(String l:u.due()){f.feed(RemoteEdits.edit(l,car));u.ack(f.ack);}for(String l:RemoteEdits.tick(car)){f.feed(l);u.ack(f.ack);}
         check("navy".equals(car.prefs.get("theme"))&&u.last.size()==1&&u.lastName().equals("테마"),"applied, the old value kept: "+u.lastName());
         Edits k=new Edits();k.load(u.save());check(k.last.size()==1&&"red".equals(k.last.get(0)[1])&&k.lastAt==u.lastAt,"kept across a restart");
         check(u.undo(9100)==1&&u.last.isEmpty()&&u.pending.size()==1,"undo: the old value as a new edit");u.car(f.maint);
         for(String l:u.due()){f.feed(RemoteEdits.edit(l,car));u.ack(f.ack);}for(String l:RemoteEdits.tick(car)){f.feed(l);u.ack(f.ack);}
         check("red".equals(car.prefs.get("theme")),"the car back to red: "+car.prefs.get("theme"));}
        System.out.println("PASS EditsTest: away queue, values first, replace, wait, reconnect, car later, refusal");
    }
}
