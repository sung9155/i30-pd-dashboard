import com.veloster.vehicle.WhyLog;

/** '—' 이유 기록 (owner 12-19): a change of reason opens or closes a line, newest first, MAX kept, lengths in words. */
public final class WhyLogTest {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    public static void main(String[] a){
        WhyLog g=new WhyLog();
        check(g.size()==0&&g.now()==0&&g.note(0,1000)==-1,"nothing yet");
        check(g.note(1,10_000)==-1&&g.size()==1&&g.open(0)&&g.length(0,false).isEmpty(),"hscan 끊김 opens a line (지금)");
        check(g.note(1,12_000)==-1&&g.size()==1,"the same reason: no new line");
        check(g.note(0,16_000)==6000&&!g.open(0)&&g.length(0,false).equals("6초")&&g.length(0,true).equals("6 s"),"back: 6 s");
        check(g.note(2,20_000)==-1&&g.note(1,200_000)==180_000&&g.why(0)==1&&g.why(1)==2&&g.length(1,false).equals("3분"),"OBD to hscan: one closes, the next opens");
        for(int i=0;i<10;i++){g.note(0,300_000+i*2000);g.note(3,301_000+i*2000);}
        check(g.size()==WhyLog.MAX&&g.why(0)==3,"MAX kept, newest first");
        check(g.at(0).matches("\\d\\d:\\d\\d"),"HH:mm "+g.at(0));
        g.note(0,301_000+9*2000+3_900_000);check(g.length(0,false).equals("1시간 5분")&&g.length(0,true).equals("1 h 5 min"),"long: "+g.length(0,false));
        System.out.println("PASS WhyLogTest");
    }
}
