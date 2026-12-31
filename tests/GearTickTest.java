// SPDX-License-Identifier: GPL-3.0-only
import com.veloster.vehicle.DriveStats;
import com.veloster.vehicle.Telemetry;

/** The predicted rpm of 람다 · 타코 · 수동 stands on the learned gear ratio: what it learns goes by the values received, not by how
 *  often the engine ticks (or a screen draws) over the same ones. Made-up drive. */
public final class GearTickTest {
    static Telemetry.Sample of(float v,long age){return new Telemetry.Sample(v,true,false,true,false,age);}
    /** 3rd at 60 km/h for 5 s, then 1 % more rpm for 1 s: values every 100 ms, looked at `ticks` times each. */
    static float learn(int ticks,boolean at){
        DriveStats d=new DriveStats();d.at=at;Telemetry.Sample[] s=new Telemetry().snapshot(0);
        for(long t=1000;t<7000;t+=100){
            for(int i=0;i<ticks;i++){long age=i*100/ticks;
                s[0]=of(t<6000?2400:2425,age);s[7]=of(60,age);s[8]=of(3,age);d.update(s,t+age);}
        }
        return d.ratios.perKmh(3);
    }
    public static void main(String[] a){
        for(boolean at:new boolean[]{false,true}){
            float one=learn(1,at);
            if(!(one>40&&one<40.417f))throw new AssertionError("learned "+one);
            for(int n:new int[]{2,4,10})if(learn(n,at)!=one)throw new AssertionError((at?"AT ":"")+n+" ticks a value: "+learn(n,at)+", one: "+one);
        }
        System.out.println("GearTickTest OK");
    }
}
