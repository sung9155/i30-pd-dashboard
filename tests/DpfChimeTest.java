import com.veloster.vehicle.CarEngine;
import com.veloster.vehicle.ClusterPicker;
import com.veloster.vehicle.DpfChime;
import com.veloster.vehicle.MaintItems;
import com.veloster.vehicle.MaintLog;
import com.veloster.vehicle.SettingsLayout;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.VehicleProfile;

/** DPF 재생 알림 (DpfChime): one ring at the start, one at the end, none for flickers, gaps or an engine switched off. Made-up values. */
public final class DpfChimeTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    static final float NA=Float.NaN;
    /** A car: seconds of a state every 81 ms (hscan), or every `step`; the rings collected as S and E. */
    static final class Car {
        final DpfChime c=new DpfChime();long t=1000000;final StringBuilder rang=new StringBuilder();long step=81,seen;
        Car run(double seconds,float regen,float rpm){
            long end=t+(long)(seconds*1000);while(t<end){t+=step;if(!Float.isNaN(regen))seen=t;feed(regen,seen,rpm);}return this;}
        /** The value stays in Telemetry but no new one comes (its sample time stands still). */
        Car stuck(double seconds,float regen,float rpm){long end=t+(long)(seconds*1000);while(t<end){t+=step;feed(regen,seen,rpm);}return this;}
        void feed(float regen,long at,float rpm){c.feed(regen,at,rpm,NA,t,t);
            int k=c.due();if(k!=0){rang.append(k==DpfChime.START?'S':'E');c.rang(t);}}
        void is(String want,String what){check(rang.toString().equals(want),what+": rang \""+rang+"\", want \""+want+"\"");}
    }
    public static void main(String[] a){
        check(!DpfChime.on,"off by default");
        DpfChime.on=true;
        new Car().run(60,0,800).run(4,1,1500).is("","4 s on: not yet");
        new Car().run(60,0,800).run(600,1,1500).is("S","a start rings once");
        new Car().run(60,0,800).run(600,1,1500).run(29,0,1500).is("S","29 s off: not yet");
        new Car().run(60,0,800).run(600,1,1500).run(600,0,1500).is("SE","the end rings once");
        new Car().run(60,0,800).run(600,1,1500).run(60,0,1500).run(600,1,1500).run(60,0,1500).is("SESE","the next regeneration rings again");
        {Car c=new Car().run(60,0,800);for(int i=0;i<50;i++)c.run(2,1,1500).run(2,0,1500);c.is("","a flickering value: silent");}
        new Car().run(60,0,800).run(600,1,1500).run(12.2,0,830).run(300,1,1500).is("S","the 12.2 s idle pause of 2026-11-05: neither an end nor a second start");
        {Car c=new Car().run(60,0,800).run(600,1,1500);for(int i=0;i<50;i++)c.run(2,0,1500).run(2,1,1500);c.is("S","flickers in a regeneration: nothing more");}
        // no value: the state stays
        new Car().run(60,0,800).run(300,1,1500).run(120,NA,1500).run(300,1,1500).is("S","no value (3) for 2 min, the same state: silent");
        new Car().run(300,NA,1500).is("","never a value (a petrol)");
        new Car().run(60,0,800).run(1,1,1500).stuck(50,1,1500).is("","one old value kept for 50 s is not a held one");
        new Car().run(60,0,800).run(300,1,1500).run(1,0,1500).stuck(58,0,1500).run(300,1,1500).is("S","an old 0 kept for a minute is no end");
        // the link gone (every value) and back
        new Car().run(60,0,800).run(300,1,1500).run(90,NA,NA).run(300,1,1500).is("S","cut 90 s, still regenerating: silent");
        new Car().run(60,0,800).run(300,1,1500).run(90,NA,NA).run(300,0,1500).is("S","cut 90 s, off afterwards: the end was not watched, silent");
        new Car().run(60,0,800).run(300,1,1500).run(90,NA,NA).run(300,1,1500).run(60,0,1500).is("SE","cut, still on, then a watched end");
        new Car().run(60,0,800).run(300,0,1500).run(90,NA,NA).run(300,0,1500).is("","cut without a regeneration: silent");
        // the engine switched off
        new Car().run(60,0,800).run(300,1,1500).run(120,0,0).is("S","switched off in a regeneration: no end");
        new Car().run(60,0,800).run(300,1,1500).run(3,0,0).run(300,0,800).is("S","switched off and on again within seconds: still no end");
        new Car().run(60,0,800).run(300,1,1500).run(10,0,800).run(60,0,0).is("S","off 10 s after the bit fell: no end");
        new Car().run(60,0,800).run(300,1,1500).run(20,NA,NA).run(200,0,0).run(300,0,800).is("S","the next start without a regeneration: silent");
        new Car().run(60,0,800).run(300,1,1500).run(600,NA,NA).run(300,1,800).is("SS","a new start that goes on regenerating is told again");
        new Car().run(60,1,0).is("","the lamp lit with the engine off (a bulb check): silent");
        // the app starts
        new Car().run(300,1,1500).is("S","up in the middle of a regeneration: told");
        new Car().run(300,0,1500).is("","up without one: silent");
        // OBD alone: a reply every 2 s, judged on the same ticks
        {Car c=new Car();c.step=2000;c.run(60,0,800).run(300,1,1500).run(60,0,1500).is("SE","OBD replies every 2 s");}
        // switched off / on
        DpfChime.on=false;{Car c=new Car().run(60,0,800).run(300,1,1500);DpfChime.on=true;c.run(60,1,1500).is("","switched on in a regeneration: its sample rang, not the start again");c.run(60,0,1500).is("E","its end rings");}
        // state(): what counts them, the chime on or off
        {DpfChime.on=false;Car c=new Car();check(c.c.state()==-1,"not judged yet");c.run(29,0,800);check(c.c.state()==-1,"under 30 s of 0");c.run(5,0,800);check(c.c.state()==0,"none");c.run(300,1,1500);check(c.c.state()==1,"regenerating");
            c.run(12,0,800);check(c.c.state()==1,"a pause is still the same one");c.run(60,1,1500).run(600,NA,NA).run(300,0,0);check(c.c.state()==1,"the engine off leaves it");c.run(60,1,800);check(c.c.state()==1,"still on at the next start: the same one");c.run(35,0,800);check(c.c.state()==0,"over");DpfChime.on=true;}
        {DpfChime c=new DpfChime();for(long t=0;t<20000;t+=81)c.feed(1,t+1,1500,NA,t,t);check(c.due()==DpfChime.START&&c.due()==DpfChime.START,"not played yet (another sound on): still due");c.rang(20000);check(c.due()==0&&c.status().contains("rang start")&&c.status().contains(">1"),"played: done, noted"+c.status());}
        check(new DpfChime().status().length()==0,"nothing in the log without a value");
        car();pause();row();
        System.out.println("PASS: DpfChimeTest ("+checks+")");
    }
    /** Through the car's frames and CarEngine: a diesel is told, the two sources never alternate, a petrol with the same bit is not. */
    private static void car(){
        Telemetry m=new Telemetry();long t=5000000;int starts=0,ends=0;
        for(int i=0;i<4000;i++){t+=81;boolean on=i>300&&i<2500;frames(m,t,on?1:0,0);
            if(i%25==0)m.obd(0x8b,new byte[]{1,(byte)(on?0:1),0,0,0,0,0},t);   // OBD says the opposite all along
            CarEngine.step(m,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});int k=CarEngine.dpf.due();if(k==DpfChime.START)starts++;if(k==DpfChime.END)ends++;if(k!=0)CarEngine.dpf.rang(t);}
        check(m.profile().fuel==VehicleProfile.Fuel.DIESEL,"a diesel");
        check(starts==1&&ends==1,"two sources that differ: one start, one end ("+starts+", "+ends+")");
        Telemetry p=new Telemetry();t+=600000;
        for(int i=0;i<1000;i++){t+=81;frames(p,t,1,90);CarEngine.step(p,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});check(CarEngine.dpf.due()==0,"a petrol: never");}
        check(p.profile().fuel==VehicleProfile.Fuel.PETROL&&!p.sample(Telemetry.DPF_REGEN,t).seen,"a petrol: no regeneration value");
    }
    /** 2026-11-05's shape, moving on the odometer: 12 s at 0 in the middle is neither an end (km since) nor a second regeneration (정비). */
    private static void pause(){
        final java.util.HashMap<String,String> kept=new java.util.HashMap<String,String>();
        MaintLog.attach(new MaintItems.Store(){public String get(String k){String v=kept.get(k);return v==null?"":v;}public void put(String k,String v){kept.put(k,v);}});
        Telemetry m=new Telemetry();long t=9000000;int[][] parts={{0,60},{1,900},{0,12},{1,300},{0,29},{0,60}};float[] end=new float[6],since=new float[6];int[] n=new int[6];
        CarEngine.step(m,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});
        for(int p=0,x=123456;p<6;p++){for(int i=0;i<parts[p][1]*10;i++){t+=100;if(i%50==0)x++;
                m.hscanPd(0xc7,0x03,new byte[]{(byte)x,(byte)(x>>8),(byte)(x>>16),0},t);frames(m,t,parts[p][0],0);
                CarEngine.step(m,t,0,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});MaintLog.tick(CarEngine.state.samples,t,t,CarEngine.dpf.state());}
            end[p]=m.dpfRegenEnd();n[p]=MaintLog.total().dpfRegens;Telemetry.Sample s=m.sample(Telemetry.DPF_SINCE_KM,t);since[p]=s.valid?s.value:Float.NaN;}
        check(n[1]==1&&n[2]==1&&n[3]==1&&n[5]==1,"one regeneration with a pause counts one: "+java.util.Arrays.toString(n));
        check(Float.isNaN(end[2])&&Float.isNaN(end[3])&&Float.isNaN(end[4]),"no end in the pause, nor before 30 s: "+java.util.Arrays.toString(end));
        // 60+900+12+300 s at 0.1 km per 5 s: the bit went off for good at 12345.6 + 25.4 (+0.1: the first frame of the part)
        check(Math.abs(end[5]-12371.1f)<.15f,"the end is where the bit went off, not where it was judged: "+end[5]);
        check(Math.abs(since[5]-1.7f)<.15f,"km since: "+since[5]);MaintLog.attach(null);
    }
    private static void frames(Telemetry m,long t,int lamp,int spark){
        m.hscanPd(0xc7,0x08,new byte[]{5,0x18,(byte)0xf0,0x0c,0x18,0x0f,0,0},t);   // 828 rpm
        m.hscanPd(0xc7,0x0c,new byte[]{0,0,0,0,0,0,(byte)spark,0},t);
        m.hscanPd(0xc7,0x0e,new byte[]{0,0x34,0x34,(byte)0xdb,0x15,(byte)lamp,0x0c,0x6e},t);
    }
    /** 설정 → 알림음: its cell on a diesel beside 변속 알림음, not there on a petrol; every other row once on both. */
    private static void row(){
        int F=SettingsLayout.FX,n=SettingsLayout.FX_VOL+1+(SettingsLayout.TAPE_SOUND?1:0)+(SettingsLayout.GEAR_VOICE?1:0);
        java.util.TreeSet<Integer> s=new java.util.TreeSet<Integer>();for(int p=0;p<SettingsLayout.count(F);p++)s.add(SettingsLayout.row(F,p));
        check(SettingsLayout.count(F)==n&&s.size()==n&&s.contains(SettingsLayout.FX_TAPE)==SettingsLayout.TAPE_SOUND&&!s.contains(SettingsLayout.FX_DPF),"petrol: every row once, no DPF row");
        SettingsLayout.diesel=true;
        try{s.clear();for(int p=0;p<SettingsLayout.count(F);p++)s.add(SettingsLayout.row(F,p));
            check(SettingsLayout.count(F)==n+1&&s.size()==n+1&&s.contains(SettingsLayout.FX_DPF)&&SettingsLayout.row(F,1)==SettingsLayout.FX_DPF,"diesel: every row once, DPF beside 변속 알림음");}
        finally{SettingsLayout.diesel=false;}
    }
}
