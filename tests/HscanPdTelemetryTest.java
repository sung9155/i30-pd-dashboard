import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Tiles;
import com.veloster.vehicle.VehicleProfile;
import com.veloster.vehicle.ObdSchedule;

/** i30 PD hscan slot fixtures taken from in-car captures (2026-10-29); checks the documented decode only. */
public final class HscanPdTelemetryTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static void equal(Telemetry t,int id,float expected,long now){
        Telemetry.Sample s=t.sample(id,now);check(s.valid&&Math.abs(s.value-expected)<0.01,"signal "+id+" expected "+expected+" got "+s.value+(s.valid?"":" (invalid)"));
    }
    private static byte[] b(int... v){byte[] r=new byte[v.length];for(int i=0;i<v.length;i++)r[i]=(byte)v[i];return r;}
    public static void main(String[] args){
        Telemetry t=new Telemetry();
        // Gate: wrong CID or wrong length never creates a value.
        t.hscanPd(0x8a,0x08,b(5,11,0xca,9,11,10,0,0x7f),1000);
        t.hscanPd(0xc7,0x08,b(5,11,0xca,9,11,10,0),1000);
        check(!t.sample(0,1000).seen,"wrong CID or length cannot create rpm");
        // EMS11 slot 0x08: idle frame captured -> 626.5 rpm (little-endian bytes 2-3).
        t.hscanPd(0xc7,0x08,b(5,11,0xca,9,11,10,0,0x7f),1000);equal(t,0,626.5f,1000);
        t.hscanPd(0xc7,0x08,b(0,0,0xff,0xff,0,0,0,0),1001);check(!t.sample(0,1001).valid,"rpm 0xffff withheld");
        // CLU11 slot 0x02: drive capture peak 0x84 -> 66 km/h; decimal bits add 0.125 steps.
        t.hscanPd(0xc7,0x02,b(0x00,0x84,0xa4,0x40),1000);equal(t,7,66f,1000);
        t.hscanPd(0xc7,0x02,b(0x40,0x13,0xa4,0x40),1001);equal(t,7,9.625f,1001);
        t.speed(37,1002);equal(t,7,9.625f,1002);check(t.sample(7,1002).valid,"OEM speed event with unknown unit must not blank hscan speed");
        t.units(b(0,25,0),1003);equal(t,7,9.625f,1003);
        t.clear();t.speed(37,1004);check(!t.sample(7,1004).valid,"after clear the OEM path behaves as before (unit unknown)");
        // Battery voltage slot 0x0a: byte3 0x8e -> 14.2 V; 0xff withheld.
        t.hscanPd(0xc7,0x0a,b(0xd8,0x80,0,0x8e,0,0,0,0),1000);equal(t,Telemetry.BAT_VOLTAGE,14.2f,1000);
        t.hscanPd(0xc7,0x0a,b(0xd8,0x80,0,0xff,0,0,0,0),1001);check(!t.sample(Telemetry.BAT_VOLTAGE,1001).valid,"voltage sentinel withheld");
        // ESP12 slot 0x13: idle frame -> ~0 G and 1.2 bar; hard brake -> 83.1 bar; diag bit withholds pressure.
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0x30,0x00,0xf7,0x0f,0x39),1000);
        equal(t,11,(float)((1011*0.01-10.23)/9.80665),1000);
        equal(t,12,(float)((1042*0.01-10.23)/9.80665),1000);
        equal(t,10,1.2f,1000);
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0xfc,0x0c,0xf7,0x8f,0x39),1001);equal(t,10,83.1f,1001);
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0xfc,0x8c,0xf7,0x8f,0x39),1002);check(!t.sample(10,1002).valid,"CYL_PRES diag bit withholds pressure");
        // SAS11 slot 0x19: -13.5 deg at rest, +464.9 deg at left full lock, speed byte2*4.
        t.hscanPd(0xc7,0x19,b(0x79,0xff,0,7,0x2b),1000);equal(t,Telemetry.STEERING,-13.5f,1000);equal(t,Telemetry.STEERING_SPEED,0,1000);
        t.hscanPd(0xc7,0x19,b(0x29,0x12,0x0d,7,0x2b),1001);equal(t,Telemetry.STEERING,464.9f,1001);equal(t,Telemetry.STEERING_SPEED,52,1001);
        t.hscanPd(0xc7,0x19,b(0x29,0x12,0xff,7,0x2b),1002);check(!t.sample(Telemetry.STEERING_SPEED,1002).valid,"steering speed sentinel withheld");
        // Gear selector slot 0x1d (byte1 low nibble, LVR12 CF_Lvr_Gear): P=0 R=7 N=6 D=5 S/manual=8; anything else unknown.
        // 0xc8 is the manual gate from the 10/29 drive log (0x1f still reported gears 1-5) - it used to decode as P.
        int[][] sel={{0xc0,0},{0xc7,1},{0xc6,2},{0xc5,3},{0xc8,4}};
        for(int[] s:sel){t.hscanPd(0xc7,0x1d,b(0,s[0],0x71,0,0,0,0,0),2000);equal(t,Telemetry.GEAR_SELECTOR,s[1],2000);}
        t.hscanPd(0xc7,0x1d,b(0,0xc1,0x71,0,0,0,0,0),2001);check(!t.sample(Telemetry.GEAR_SELECTOR,2001).valid,"unknown selector code withheld");
        check(Telemetry.selectorLabel(0).equals("P")&&Telemetry.selectorLabel(1).equals("R")&&Telemetry.selectorLabel(2).equals("N")&&Telemetry.selectorLabel(3).equals("D")&&Telemetry.selectorLabel(4).equals("M"),"selector labels");
        // Current gear slot 0x1f (byte2 high nibble): 3rd gear valid; R (0xe) and P/N (0) are not forward gears.
        t.hscanPd(0xc7,0x1f,b(0,0xa0,0x30,0,0,0,0,0),1000);equal(t,8,3,1000);
        t.hscanPd(0xc7,0x1f,b(0,0xa0,0xe0,0,0,0,0,0),1001);check(!t.sample(8,1001).valid,"reverse is not a forward gear number");
        t.hscanPd(0xc7,0x1f,b(0,0xa0,0x00,0,0,0,0,0),1002);check(!t.sample(8,1002).valid,"P/N has no gear number");
        t.hscanPd(0xc7,0x1f,b(0,0x9d,0x70,0x0f,0,0,0,0),1003);equal(t,8,7,1003);check(Telemetry.gearLabel(7).equals("7"),"7th gear of the 7DCT");
        // EMS16 slot 0x0c raw 0 (-35.6 deg) is never real timing: a diesel's empty slot frozen at zeros must not read as petrol.
        Telemetry dz=new Telemetry();
        for(int k=0;k<5;k++){dz.hscanPd(0xc7,0x0c,b(0,0,0,0,0,0,0,0),1000+k);dz.hscanPd(0xc7,0x08,b(0,0,0xe0,0x2e,0,0,0,0),1000+k);}
        check(!dz.sample(Telemetry.SPARK,1005).valid,"spark raw 0 withheld");
        check(!dz.profile().hasSpark,"zeroed spark slot + 3000 rpm max stays diesel");
        // Shift target range and LEDs: petrol 3000-6700, diesel the same range scaled by the redline ratio; 15 LEDs over
        // the last quarter below the target (100 rpm each at 6000 as before, 50 at 3000).
        com.veloster.vehicle.VehicleProfile pet=com.veloster.vehicle.VehicleProfile.PETROL_DCT,dsl=com.veloster.vehicle.VehicleProfile.DIESEL_DCT;
        check(pet.shiftMin==3000&&pet.shiftMax==6700&&pet.shiftDefault==6000,"petrol shift range 3000-6700");
        check(dsl.shiftMin==2100&&dsl.shiftMax==4700&&dsl.shiftDefault==4200,"diesel shift range scaled by 4600/6500");
        check(com.veloster.vehicle.ShiftGuide.clamp(2500,pet.shiftMin,pet.shiftMax)==3000,"below the range clamps to 3000");
        check(com.veloster.vehicle.ShiftGuide.target(0,dsl)==4200&&com.veloster.vehicle.ShiftGuide.target(0,pet)==6000,"unset target = profile default");
        check(com.veloster.vehicle.ShiftGuide.target(6000,dsl)==4600&&com.veloster.vehicle.ShiftGuide.target(3500,pet)==3500,"saved target clamps to the profile, never past the redline (diesel 4600)");
        Telemetry sg=new Telemetry();sg.hscanPd(0xc7,0x1d,b(0,0xc5,0x71,0,0,0,0,0),5000);   // lever in D: a DCT
        sg.hscanPd(0xc7,0x02,b(0,100,0,0),5000);sg.hscanPd(0xc7,0x1f,b(0,0xa0,0x30,0,0,0,0,0),5000);
        int[][] cases={{6000,4499,0},{6000,4500,1},{6000,5950,15},{3000,2000,0},{3000,2250,1},{3000,2990,15}};
        for(int[] k:cases){int q=k[1]*4;sg.hscanPd(0xc7,0x08,b(0,0,q&255,q>>8,0,0,0,0),5000);
            com.veloster.vehicle.ShiftGuide.Cue cue=com.veloster.vehicle.ShiftGuide.evaluate(sg.snapshot(5000),k[0],pet,5000);
            check(cue.leds==k[2]&&!cue.shift,"target "+k[0]+" at "+k[1]+" rpm: "+k[2]+" LEDs (got "+cue.leds+")");}
        sg.hscanPd(0xc7,0x08,b(0,0,(3000*4)&255,(3000*4)>>8,0,0,0,0),5000);
        check(com.veloster.vehicle.ShiftGuide.evaluate(sg.snapshot(5000),3000,pet,5000).shift,"3000 target reached in 3rd: SHIFT");
        // Manual (6MT): a nonzero EMS_H12 shift-indicator gear (0x10 byte6 bits 2-5) marks the manual; the gear itself
        // comes from rpm / speed (EMS11 / CLU11) against the 6MT ratios. EMS and TCU slot values are not displayed.
        Telemetry mt=new Telemetry();
        mt.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),1000);check(!mt.sample(8,1000).valid,"the shift-indicator gear is not shown");
        mt.hscanPd(0xc7,0x02,b(0,120,0,0),1001);                     // 60 km/h
        mt.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),1002);check(!mt.sample(8,1002).valid,"a match is not shown before it holds");
        mt.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),1302);equal(mt,8,3,1302); // 2809 rpm at 60 km/h = 3rd, held 300 ms
        mt.hscanPd(0xc7,0x1f,b(0,0,0x10,0,0,0,0,0),1303);equal(mt,8,3,1303);   // a stale "1" in the TCU slot is ignored
        // Heel-toe 3->2 at 60 km/h: clutch in (1500), blip through 3200, past 2nd's window (4260) to an overshoot (5000),
        // back to 4260 and the clutch out. The 3 stays through the blip; 2 shows once it has held 300 ms.
        int[] blip={1500,3200,4260,5000,4260};long at=1400;
        for(int rpm:blip){int n=rpm*4;mt.hscanPd(0xc7,0x08,b(0,0,n&255,n>>8,0,0,0,0),at);equal(mt,8,3,at);at+=100;}
        mt.hscanPd(0xc7,0x08,b(0,0,(4260*4)&255,(4260*4)>>8,0,0,0,0),at+=250);equal(mt,8,2,at);
        int n6=Math.round(100*8.1f*4.467f*0.633f*4);mt.hscanPd(0xc7,0x02,b(0,200,0,0),at+=10);
        mt.hscanPd(0xc7,0x08,b(0,0,n6&255,n6>>8,0,0,0,0),at+=10);mt.hscanPd(0xc7,0x08,b(0,0,n6&255,n6>>8,0,0,0,0),at+=300);
        equal(mt,8,6,at);   // 100 km/h in 6th
        mt.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),at+=10);equal(mt,8,6,at);   // clutch in (900 rpm): still 6 at first
        mt.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),at+=300);check(!mt.sample(8,at).valid,"clutch held in: no gear");
        // With the clutch bit (EMS12 CLU_ACK, byte3 bit7) once it has toggled: clutch in at 60 km/h keeps 3rd through
        // 900 rpm, the clutch out at 4260 rpm shows 2nd after the hold, clutch in at a standstill shows no gear.
        Telemetry cl=new Telemetry();long t2=1000;
        cl.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t2);cl.hscanPd(0xc7,0x02,b(0,120,0,0),t2);
        cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t2);cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t2);
        cl.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t2+=10);cl.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t2+=300);equal(cl,8,3,t2);
        cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t2+=10);
        cl.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),t2+=10);cl.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),t2+=1000);equal(cl,8,3,t2);
        cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t2+=10);
        int n2=4260*4;cl.hscanPd(0xc7,0x08,b(0,0,n2&255,n2>>8,0,0,0,0),t2+=10);equal(cl,8,3,t2);
        cl.hscanPd(0xc7,0x08,b(0,0,n2&255,n2>>8,0,0,0,0),t2+=300);equal(cl,8,2,t2);
        cl.hscanPd(0xc7,0x02,b(0,0,0,0),t2+=10);cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t2);
        cl.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),t2+=10);cl.hscanPd(0xc7,0x08,b(0,0,0x10,0x0e,0,0,0,0),t2+=300);
        check(!cl.sample(8,t2).valid,"clutch in at a standstill: no gear");
        // Off the pedal in 3rd, no clutch: 40 km/h at 750 rpm with fuel flowing (lugging, no ratio) stays 3, not N.
        {Telemetry og=new Telemetry();long t6=1000;
        og.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t6);og.hscanPd(0xc7,0x02,b(0,120,0,0),t6);
        og.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t6);og.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t6);
        og.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t6+=10);og.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t6+=300);equal(og,8,3,t6);
        og.hscanPd(0xc7,0x02,b(0,80,0,0),t6+=10);og.hscanPd(0xc7,0x21,b(11,0,0,0,0,0),t6);
        og.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t6+=10);og.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t6+=1000);equal(og,8,3,t6);}
        // Slowing in 2nd with the clutch out: under 8 km/h no ratio can be read, the 2 stays (no clutch, no gear change).
        // Clutch in, then out at the same slow speed: the old gear is stale, so no gear until a ratio matches.
        {Telemetry sl=new Telemetry();long t5=1000;
        sl.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t5);sl.hscanPd(0xc7,0x02,b(0,60,0,0),t5);   // 30 km/h
        sl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t5);sl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t5);
        int q2=Math.round(30*8.1f*4.467f*1.962f)*4;sl.hscanPd(0xc7,0x08,b(0,0,q2&255,q2>>8,0,0,0,0),t5+=10);
        sl.hscanPd(0xc7,0x08,b(0,0,q2&255,q2>>8,0,0,0,0),t5+=300);equal(sl,8,2,t5);
        sl.hscanPd(0xc7,0x02,b(0,10,0,0),t5+=10);   // 5 km/h at 1000 rpm, clutch out
        sl.hscanPd(0xc7,0x08,b(0,0,0xa0,0x0f,0,0,0,0),t5+=10);sl.hscanPd(0xc7,0x08,b(0,0,0xa0,0x0f,0,0,0,0),t5+=1000);equal(sl,8,2,t5);
        sl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t5+=10);sl.hscanPd(0xc7,0x08,b(0,0,0xa0,0x0f,0,0,0,0),t5+=10);
        sl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t5+=10);
        sl.hscanPd(0xc7,0x08,b(0,0,0xa0,0x0f,0,0,0,0),t5+=10);sl.hscanPd(0xc7,0x08,b(0,0,0xa0,0x0f,0,0,0,0),t5+=300);
        check(!sl.sample(8,t5).valid,"clutch pressed and let out slowly: old gear dropped");}
        // Clutch out at a standstill with the engine running can only be neutral: N.
        cl.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t2+=10);
        cl.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t2+=10);cl.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t2+=300);
        equal(cl,8,0,t2);check(Telemetry.gearText(cl.sample(8,t2).value,Float.NaN,com.veloster.vehicle.VehicleProfile.PETROL_MT).equals("N")
            &&Telemetry.gearLabel(0).equals("N"),"clutch out at a standstill: N");
        // Neutral rev-match blip with the clutch out, 60 km/h in 3rd: the rpm climbs slowly through 2nd's window
        // (3895-4660 rpm, 80 ms steps, 400 ms inside it) and drops. Every climbing step matches 2nd, so the plain 300 ms
        // hold showed 2; the rpm/speed ratio keeps moving (> 8 % within the hold), so 3rd stays.
        Telemetry nb=new Telemetry();long t3=1000;
        nb.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t3);nb.hscanPd(0xc7,0x02,b(0,120,0,0),t3);
        nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t3);nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t3);
        nb.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t3+=300);equal(nb,8,3,t3);
        for(int rpm:new int[]{3900,4050,4200,4350,4500,4650,3600,2900}){
            int q=rpm*4;nb.hscanPd(0xc7,0x08,b(0,0,q&255,q>>8,0,0,0,0),t3+=80);equal(nb,8,3,t3);}
        nb.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t3+=80);nb.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t3+=300);equal(nb,8,3,t3);
        // Clutch in and out to take it out of gear (without the clutch the 3 would stay), then
        nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0xe5,0x2b,0,0,0,0),t3+=10);
        nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t3+=10);
        // coasting in neutral at 40 km/h: 750 rpm, pedal off, idle fuel (0.5 L/h) and no gear matching -> N after the hold.
        // The same with a fuel cut (engine braking, so a gear is in) is not called N.
        nb.hscanPd(0xc7,0x02,b(0,80,0,0),t3+=10);nb.hscanPd(0xc7,0x21,b(11,0,0,0,0,0),t3);
        nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=150);equal(nb,8,3,t3);
        nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=200);equal(nb,8,0,t3);
        nb.hscanPd(0xc7,0x21,b(0,0,0,0,0,0),t3+=10);
        nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=300);
        check(!nb.sample(8,t3).valid,"fuel cut off the pedal: not N");
        // A pedal press near idle (the blip starting) is not N either.
        nb.hscanPd(0xc7,0x21,b(11,0,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,40,0x10),t3);
        nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t3+=300);
        check(!nb.sample(8,t3).valid,"pedal pressed: not N");
        // Half-clutch crawl that reads as released: 10 km/h at 800 rpm, pedal off, idle fuel, no gear matching. Below
        // 15 km/h this is not called N.
        nb.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t3+=10);nb.hscanPd(0xc7,0x02,b(0,20,0,0),t3);
        nb.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t3+=10);nb.hscanPd(0xc7,0x08,b(0,0,0x80,0x0c,0,0,0,0),t3+=300);
        check(!nb.sample(8,t3).valid,"half-clutch crawl under 15 km/h: not N");
        // Reverse: EMS_H12 DesCurGr with the R code (14 or 7, no arrow) shows R at once, even at a speed and rpm that
        // match 1st (reverse 3.583 vs 1st 3.308); leaving reverse goes back to the ratio match. The rear camera view
        // (PGS 1/3) means reverse too.
        Telemetry rv=new Telemetry();long t4=1000;
        rv.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t4);rv.hscanPd(0xc7,0x02,b(0,20,0,0),t4);   // 10 km/h
        int r1=Math.round(10*8.1f*4.467f*3.583f*4);
        rv.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,14<<2,0),t4+=10);rv.hscanPd(0xc7,0x08,b(0,0,r1&255,r1>>8,0,0,0,0),t4+=10);
        equal(rv,8,14,t4);check(Telemetry.gearText(rv.sample(8,t4).value,Float.NaN,com.veloster.vehicle.VehicleProfile.PETROL_MT).equals("R")
            &&Telemetry.gearLabel(14).equals("R"),"DesCurGr R code: R at once");
        rv.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,7<<2,0),t4+=10);rv.hscanPd(0xc7,0x08,b(0,0,r1&255,r1>>8,0,0,0,0),t4+=10);equal(rv,8,14,t4);
        rv.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,1<<2,0),t4+=10);
        int f1=Math.round(10*8.1f*4.467f*3.308f*4);
        rv.hscanPd(0xc7,0x08,b(0,0,f1&255,f1>>8,0,0,0,0),t4+=10);equal(rv,8,14,t4);
        rv.hscanPd(0xc7,0x08,b(0,0,f1&255,f1>>8,0,0,0,0),t4+=300);equal(rv,8,1,t4);
        rv.rearView(1);rv.hscanPd(0xc7,0x08,b(0,0,f1&255,f1>>8,0,0,0,0),t4+=10);equal(rv,8,14,t4);
        rv.rearView(0);rv.hscanPd(0xc7,0x08,b(0,0,f1&255,f1>>8,0,0,0,0),t4+=10);rv.hscanPd(0xc7,0x08,b(0,0,f1&255,f1>>8,0,0,0,0),t4+=300);
        equal(rv,8,1,t4);
        // Idle target (EMS_H12 byte5 *10 = 750 rpm). Neutral coast from 40 to 34 km/h at 750 rpm: at 34 km/h idle rpm fits
        // 6th's window, but the engine stays on its idle target while the speed has drifted > 5 %, so N stays (no 6).
        Telemetry it=new Telemetry();long t5=1000;
        it.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,75,1<<2,0),t5);it.hscanPd(0xc7,0x21,b(11,0,0,0,0,0),t5);
        it.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t5);it.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t5);
        for(int v=40;v>=34;v--){it.hscanPd(0xc7,0x02,b(0,v*2,0,0),t5+=200);it.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t5);}
        check(Telemetry.mtGear(750,34)==6,"34 km/h at idle rpm fits 6th");
        it.hscanPd(0xc7,0x08,b(0,0,0xb8,0x0b,0,0,0,0),t5+=300);equal(it,8,0,t5);
        // A steady in-gear idle crawl: 3rd at 16 km/h sits on the idle target but keeps its speed, so it stays 3rd.
        Telemetry ic=new Telemetry();long t6=1000;
        ic.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,75,1<<2,0),t6);ic.hscanPd(0xc7,0x21,b(11,0,0,0,0,0),t6);
        ic.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),t6);ic.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),t6);
        ic.hscanPd(0xc7,0x02,b(0,32,0,0),t6);int r3=Math.round(16*8.1f*4.467f*1.294f*4);
        for(int i=0;i<8;i++)ic.hscanPd(0xc7,0x08,b(0,0,r3&255,r3>>8,0,0,0,0),t6+=200);
        check(Math.abs(r3/4f-750)<=15,"3rd at 16 km/h runs at the idle target");equal(ic,8,3,t6);
        for(int g=1;g<=6;g++){float r=new float[]{3.308f,1.962f,1.294f,0.976f,0.778f,0.633f}[g-1];
            check(Telemetry.mtGear(40*8.1f*4.467f*r*1.07f,40)==g&&Telemetry.mtGear(40*8.1f*4.467f*r*0.93f,40)==g,"6MT gear "+g+" within +-7 %");}
        // The same EMS_H12 value is the cluster's shift recommendation: +gear with the up arrow (byte6 bit0), -gear down (bit1).
        mt.hscanPd(0xc7,0x10,b(0,0,0,0,0,0,(4<<2)|1,0),at+=1);equal(mt,Telemetry.SHIFT_HINT,4,at);
        check(Telemetry.shiftHint(mt.sample(Telemetry.SHIFT_HINT,at).value).equals("▲4"),"upshift hint ▲4");
        mt.hscanPd(0xc7,0x10,b(0,0,0,0,0,0,(2<<2)|2,0),at+=1);check(Telemetry.shiftHint(mt.sample(Telemetry.SHIFT_HINT,at).value).equals("▼2"),"downshift hint ▼2");
        mt.hscanPd(0xc7,0x10,b(0,0,0,0,0,0,1<<2,0),at+=1);check(!mt.sample(Telemetry.SHIFT_HINT,at).valid,"no arrow: no hint");
        check(Telemetry.shiftHint(Float.NaN).isEmpty(),"unknown hint draws nothing");
        mt=new Telemetry();  // 7DCT: EMS gear 0, the TCU gear stands
        mt.hscanPd(0xc7,0x1f,b(0,0xa0,0x30,0,0,0,0,0),1000);mt.hscanPd(0xc7,0x10,b(0,0x26,0,0,0,0,0,0),1001);equal(mt,8,3,1001);
        // CLU12 odometer slot 0x03: 24-bit LE * 0.1 km (opendbc) -> 12345.6 km.
        t.hscanPd(0xc7,0x03,b(0x40,0xe2,0x01,0x00),1000);equal(t,Telemetry.ODOMETER,12345.6f,1000);
        // EMS11 TQI engine load (byte4 *0.390625) and ESP12 yaw rate (bytes5-6 13bit) within the confirmed frames.
        t.hscanPd(0xc7,0x08,b(5,11,0xca,9,0xb8,10,0,0x7f),1000);equal(t,Telemetry.ENGINE_LOAD,71.875f,1000);
        t.hscanPd(0xc7,0x08,b(5,11,0xca,9,0xff,10,0,0x7f),1001);check(!t.sample(Telemetry.ENGINE_LOAD,1001).valid,"load sentinel withheld");
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0x30,0x00,0x00,0x10,0x39),1002);equal(t,Telemetry.YAW,4096*0.01f-40.95f,1002);
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0x30,0x00,0x00,0x50,0x39),1003);check(!t.sample(Telemetry.YAW,1003).valid,"yaw diag bit withholds");
        // TPMS slot 0x20: unknown until byte1 flag is 1, then four psi values.
        t.hscanPd(0xc7,0x20,b(0,0,0xff,0xff,0xff,0xff),1000);
        for(int i=0;i<4;i++)check(!t.sample(Telemetry.TPMS_FL+i,1000).valid,"TPMS unknown before sensors report");
        t.hscanPd(0xc7,0x20,b(0,1,0x21,0x22,0x21,0x22),1001);
        equal(t,Telemetry.TPMS_FL,33,1001);equal(t,Telemetry.TPMS_FR,34,1001);equal(t,Telemetry.TPMS_RL,33,1001);equal(t,Telemetry.TPMS_RR,34,1001);
        t.hscanPd(0xc7,0x20,b(0,1,0x21,0xff,0x21,0x22),1002);check(!t.sample(Telemetry.TPMS_FR,1002).valid&&t.sample(Telemetry.TPMS_FL,1002).valid,"per-tire sentinel withheld independently");
        // Intake air temperature slot 0x0b byte2: 0x6e -> 34.5C, 0x66 -> 28.5C, 0xff withheld.
        t.hscanPd(0xc7,0x0b,b(0,0,0x6e,0x9d,0xd4,9,0x9d,4),1000);equal(t,Telemetry.INTAKE,34.5f,1000);
        t.hscanPd(0xc7,0x0b,b(0,0,0x66,0x9d,0xd4,9,0x9d,4),1001);equal(t,Telemetry.INTAKE,28.5f,1001);
        t.hscanPd(0xc7,0x0b,b(0,0,0xff,0x9d,0xd4,9,0x9d,4),1002);check(!t.sample(Telemetry.INTAKE,1002).valid,"intake sentinel withheld");
        // EMS12 slot 0x09: coolant byte1 (0x95 -> 63.75 C at warm-up start, 0xb0 -> 84 C) and pedal byte6.
        // The oil slot (1) is not the coolant: it comes from the ECU over OBD (E001) only.
        t.hscanPd(0xc7,0x09,b(0xe3,0x95,0x80,0x8c,0x11,0x24,0x00,0x10),1000);equal(t,2,63.75f,1000);equal(t,9,0,1000);
        t.hscanPd(0xc7,0x09,b(0xe3,0xb0,0x80,0x8c,0x11,0x24,0x94,0x10),1001);equal(t,2,84f,1001);equal(t,9,57.8125f,1001);check(!t.sample(1,1001).valid,"EMS12 does not fill the oil slot");
        t.hscanPd(0xc7,0x09,b(0xe3,0xff,0x80,0x8c,0x11,0x24,0xff,0x10),1002);check(!t.sample(2,1002).valid&&!t.sample(9,1002).valid&&!t.sample(1,1002).valid,"coolant/pedal sentinels withheld");
        // EMS19 slot 0x0e boost: withheld until EMS14 baro (0x0a byte0 0xd8 -> 748.7 mmHg) arrives, then gauge bar.
        Telemetry u=new Telemetry();
        u.hscanPd(0xc7,0x0c,b(0,0,0,0,0,0,0x5e,0),999);   // petrol ignition timing seen: the petrol boost layout
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0,0,0x80,0),1000);check(!u.sample(Telemetry.BOOST,1000).valid,"boost needs baro first");
        u.hscanPd(0xc7,0x0a,b(0xd8,0x80,0,0x8e,0,0,0,0),1001);
        float baro=(27*10.731613f+458.98f)*1.33322f;
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0,0,0x80,0),1002);equal(u,Telemetry.BOOST,(739*1.322f-baro)/1000f,1002);
        check(Math.abs(u.sample(Telemetry.BOOST,1002).value+0.02f)<0.01f,"idle boost about -0.02 bar");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x50,0x59,0,0,0x80,0),1003);check(u.sample(Telemetry.BOOST,1003).value<0,"idle to +0.89 in one sample is a lone jump: dropped");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x50,0x59,0,0,0x80,0),1004);check(u.sample(Telemetry.BOOST,1004).value>0.8f,"1885 hPa drive peak is about +0.89 bar once two samples agree");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x50,0xda,0,0,0x80,0),1005);u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x50,0xda,0,0,0x80,0),1006);
        check(Math.abs(u.sample(Telemetry.BOOST,1006).value-0.89f)<0.01f,"3.62 bar (in-car lift-off MAX) is never shown, even twice");
        // Diesel (drive 2026-11-05): the timing slot stays 0 with the engine running; boost comes from 0x0e byte1 x 16.78 hPa + 256 (OBD MAP fit 2026-11-08).
        // The bytes are the log's: idle 00 34 33 db 14 00 0c 79 (petrol layout would read about +3.6 bar), flat out byte1 129.
        Telemetry dzb=new Telemetry();
        dzb.hscanPd(0xc7,0x0a,b(0xd8,0x80,0,0x8e,0,0,0,0),900);
        dzb.hscanPd(0xc7,0x0e,b(0,0x34,0x33,0xdb,0x14,0,0x0c,0x79),901);check(!dzb.sample(Telemetry.BOOST,901).valid,"no boost before the engine type is known");
        for(int k=0;k<5;k++){dzb.hscanPd(0xc7,0x08,b(0,0,0x60,0x0d,0,0,0,0),902+k);dzb.hscanPd(0xc7,0x0c,b(0x1b,0x20,0,0x30,0,0x61,0,0x35),902+k);}
        check(dzb.profile().fuel==com.veloster.vehicle.VehicleProfile.Fuel.DIESEL,"a zeroed timing slot with the engine running is a diesel at once, before 2000 rpm");
        dzb.hscanPd(0xc7,0x0e,b(0,0x34,0x33,0xdb,0x14,0,0x0c,0x79),910);
        check(Math.abs(dzb.sample(Telemetry.BOOST,910).value-(52*16.78f+256f-baro)/1000f)<0.001f&&Math.abs(dzb.sample(Telemetry.BOOST,910).value-0.13f)<0.05f,"diesel idle: byte1 52 is a little over baro: "+dzb.sample(Telemetry.BOOST,910).value);
        dzb.hscanPd(0xc7,0x0e,b(0,0x81,0x3a,0xb5,0x14,0,0x13,0x77),911);dzb.hscanPd(0xc7,0x0e,b(0,0x81,0x3a,0xb5,0x14,0,0x13,0x77),912);
        check(Math.abs(dzb.sample(Telemetry.BOOST,912).value-(129*16.78f+256f-baro)/1000f)<0.001f,"diesel flat out: byte1 129 is about +1.4 bar");
        // DPF from the same slot (a drive of 2026-11-05, the owner felt the regeneration): byte5 1 = regenerating, byte4 soot.
        check(dzb.sample(Telemetry.DPF_SOOT,912).value==12.5f&&dzb.sample(Telemetry.DPF_REGEN,912).value==0,"diesel morning: soot 20 x 0.625 = 12.5 g, no regeneration");
        dzb.hscanPd(0xc7,0x03,new byte[]{(byte)0xfe,(byte)0xe3,0x1f,0},913);   // CLU12 odometer 208998.2 km
        float odo0=dzb.sample(Telemetry.ODOMETER,913).value;
        dzb.hscanPd(0xc7,0x0e,b(0,0x3a,0x39,0x55,0x15,0x01,0x0f,0x7f),914);
        check(dzb.sample(Telemetry.DPF_REGEN,914).value==1&&dzb.sample(Telemetry.DPF_SOOT,914).value==13.125f,"byte5 1: regenerating, soot 21 x 0.625");
        dzb.hscanPd(0xc7,0x0e,b(0x16,0x36,0x39,0xd9,0x0b,0x00,0x0c,0x75),915);
        check(dzb.sample(Telemetry.DPF_REGEN,915).value==0&&dzb.sample(Telemetry.DPF_SOOT,915).value==6.875f,"regeneration over at soot 11 x 0.625");
        dzb.dpfRegenJudged(1);check(Float.isNaN(dzb.dpfRegenEnd()),"the bit off is not the end yet (a pause of 12 s on 2026-11-05)");
        dzb.dpfRegenJudged(0);check(Math.abs(odo0-208998.2f)<0.05f&&dzb.dpfRegenEnd()==odo0,"judged over: the odometer where the bit went off");
        dzb.obd(Telemetry.DID_SOOT,new byte[]{0,0,0,0,0x10,0},916);   // 22 ED1D answers: its grams win from then on
        dzb.hscanPd(0xc7,0x0e,b(0x16,0x36,0x39,0xd9,0x0b,0x00,0x0c,0x75),917);
        check(Math.abs(dzb.sample(Telemetry.DPF_SOOT,917).value-16f)<0.01f,"ED1D soot replaces the hscan byte");
        // Brake lamps: another PD (diesel drives 2026-11-05, a 6MT owner's photo) sends switch 0 and 1-2 bar with the foot off.
        check(Telemetry.braking(1,0)&&!Telemetry.braking(0,59.3f),"braking: the switch decides when it is known (a held brake keeps pressure)");
        check(Telemetry.braking(Float.NaN,59.3f)&&!Telemetry.braking(Float.NaN,1.9f)&&!Telemetry.braking(Float.NaN,Float.NaN),"no switch: over 3 bar");
        Telemetry pdp=new Telemetry();   // a petrol never shows DPF from this slot
        pdp.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0x15,0x01,0x80,0),900);
        check(!pdp.sample(Telemetry.DPF_REGEN,900).valid&&!pdp.sample(Telemetry.DPF_SOOT,900).valid,"no DPF before a diesel is known");
        // diesel boost scale check: OBD MAP paired with byte1 then, fitted over the drive (11-08: idle 52 <-> 109-114 kPa)
        check(dzb.boostFit().isEmpty(),"no fit before two MAP replies");
        dzb.hscanPd(0xc7,0x0e,b(0,52,0x33,0xdb,0x14,0,0x0c,0x79),920);dzb.obd(0x0b,new byte[]{(byte)110},921);
        dzb.hscanPd(0xc7,0x0e,b(0,102,0x33,0xdb,0x14,0,0x0c,0x79),922);dzb.obd(0x0b,new byte[]{(byte)210},923);
        check(dzb.boostFit().contains("n 2 b1 52-102: MAP kPa = 2.000 x b1 +6.0"),"two pairs: 2 kPa a count, +6 kPa: "+dzb.boostFit());
        Telemetry ptb=new Telemetry();   // a petrol never takes the diesel path, even with a few zero timing frames first
        ptb.hscanPd(0xc7,0x0a,b(0xd8,0x80,0,0x8e,0,0,0,0),900);
        for(int k=0;k<3;k++){ptb.hscanPd(0xc7,0x08,b(0,0,0x60,0x0d,0,0,0,0),901+k);ptb.hscanPd(0xc7,0x0c,b(0,0,0,0,0,0,0,0),901+k);}
        ptb.hscanPd(0xc7,0x0c,b(0,0,0,0,0,0,0x5e,0),905);ptb.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0,0,0x80,0),906);
        check(Math.abs(ptb.sample(Telemetry.BOOST,906).value+0.02f)<0.01f,"petrol keeps the verified layout");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0xc0,0x8d,0,0,0x80,0),1007);check(u.sample(Telemetry.BOOST,1007).value<1f,"lone rise to +2.0 bar dropped");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0xd0,0x7a,0,0,0x80,0),1008);check(u.sample(Telemetry.BOOST,1008).value>1.5f,"+0.7 bar rise to +1.6 (hard spool) shown");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0,0,0x80,0),1009);check(u.sample(Telemetry.BOOST,1009).value<0,"lift-off fall from +1.6 to idle shown at once");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x30,0x55,0,0,0x80,0),1010);check(u.sample(Telemetry.BOOST,1010).value<0,"+0.82 bar in one sample from idle held");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x30,0x55,0,0,0x80,0),1011);check(Math.abs(u.sample(Telemetry.BOOST,1011).value-0.80f)<0.01f,"and shown once the next sample agrees");
        u.hscanPd(0xc7,0x0e,b(0x1d,0x1d,0x39,0x2e,0,0,0x80,0),2500);check(u.sample(Telemetry.BOOST,2500).value<0,"after a 1 s gap any in-range value is taken");
        // CLU13 drive mode (slot 0x04 byte2 &3) and EPB11 park brake (slot 0x12 EPB_STATUS) - 10/30 tagged captures.
        int[][] mode={{0x00,0},{0x03,3},{0x01,1}};
        for(int[] m:mode){t.hscanPd(0xc7,0x04,b(0x80,0x19,m[0],0x11,0x05,0,0,0x78),3000);equal(t,Telemetry.DRIVE_MODE,m[1],3000);}
        check(Telemetry.driveModeLabel(0).equals("NORMAL")&&Telemetry.driveModeLabel(1).equals("SPORT")&&Telemetry.driveModeLabel(3).equals("ECO"),"drive mode labels");
        t.hscanPd(0xc7,0x04,b(0x80,0x19,0x02,0x11,0x05,0,0,0x78),3001);check(!t.sample(Telemetry.DRIVE_MODE,3001).valid,"unseen drive mode code withheld");
        t.hscanPd(0xc7,0x12,b(0x01,0x00,0x10,0x21,0x8d,0x02,0x3c),3000);equal(t,Telemetry.PARK_BRAKE,1,3000);
        check("ON".equals(Telemetry.label(Telemetry.PARK_BRAKE,1)),"park brake label");
        t.hscanPd(0xc7,0x12,b(0x00,0x00,0x08,0x21,0x00,0x00,0x3c),3001);equal(t,Telemetry.PARK_BRAKE,0,3001);
        t.hscanPd(0xc7,0x12,b(0x00,0x00,0x18,0x21,0x00,0x00,0x3c),3002);check(!t.sample(Telemetry.PARK_BRAKE,3002).valid,"unseen EPB state withheld");
        // Added 10/30: TPS, torque pair, range, trip average, fuel rate (bytes from the 10/29-30 logs).
        t.hscanPd(0xc7,0x09,b(0,0xb0,0,0x8c,0x11,0x24,0x10,0x10),3100);equal(t,Telemetry.THROTTLE_POS,0x24*0.4694836f-15.0234742f,3100);
        t.hscanPd(0xc7,0x08,b(0,0x95,0x40,0x0c,0x8f,0x07,0x30,0),3100);equal(t,Telemetry.TORQUE_CORR,0x95*0.390625f,3100);equal(t,Telemetry.TORQUE_FRICTION,0x07*0.390625f,3100);
        t.hscanPd(0xc7,0x04,b(0x00,0x19,0x01,0x10,0x05,0,0,0x38),3100);equal(t,Telemetry.RANGE,272,3100);equal(t,Telemetry.AVG_FUEL,10.0f,3100);
        t.hscanPd(0xc7,0x04,b(0xc0,0xff,0x00,0xff,0x07,0,0,0x38),3101);check(!t.sample(Telemetry.AVG_FUEL,3101).valid&&!t.sample(Telemetry.RANGE,3101).valid,"0x3ff average / range withheld");
        t.hscanPd(0xc7,0x21,b(0x0b,0x00,0x6f,0,0,0),3100);equal(t,Telemetry.FUEL_RATE,11*0.04608f,3100);
        check(Math.abs(t.sample(Telemetry.FUEL_RATE,3100).value-0.51f)<0.01f,"idle fuel about 0.5 L/h");
        // EMS16 spark timing, TCS13 DriverBraking, MDPS11 driver torque (bytes from the 10/29 drive log).
        t.hscanPd(0xc7,0x0c,b(0x01,0x4d,0x4f,0x30,0xff,0xde,0xa7,0x4a),3200);equal(t,Telemetry.SPARK,27.0f,3200);
        t.hscanPd(0xc7,0x0c,b(0x01,0x4d,0x4f,0x30,0xff,0xde,0xff,0x4a),3201);check(!t.sample(Telemetry.SPARK,3201).valid,"spark sentinel withheld");
        // Brake switch = EMS12 BRAKE_ACT byte4 bits 0-1 (2 pressed, 1 released); TCS13 DriverBraking no longer writes it.
        t.hscanPd(0xc7,0x09,b(0x00,0xa0,0,0,0x02,0x24,0,0),3200);equal(t,Telemetry.BRAKE_SWITCH,1,3200);
        t.hscanPd(0xc7,0x1b,b(0x00,0xa0,0,0,0x6c,0x24,0x1d,0x80),3201);equal(t,Telemetry.BRAKE_SWITCH,1,3201);
        t.hscanPd(0xc7,0x09,b(0x00,0xa0,0,0,0x01,0x24,0,0),3202);equal(t,Telemetry.BRAKE_SWITCH,0,3202);
        // Brake pressure rests at 1-2 bar with the pedal up: with the switch known off it reads 0 (no "slightly pressed"), pressed it is the pressure.
        t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0x30,0x00,0xf7,0x0f,0x39),3203);equal(t,10,0f,3203);
        t.hscanPd(0xc7,0x09,b(0x00,0xa0,0,0,0x02,0x24,0,0),3204);t.hscanPd(0xc7,0x13,b(0xf3,0x43,0x82,0xfc,0x0c,0xf7,0x8f,0x39),3204);equal(t,10,83.1f,3204);
        t.hscanPd(0xc7,0x09,b(0x00,0xa0,0,0,0x01,0x24,0,0),3205);
        t.hscanPd(0xc7,0x17,b(0x80,0x70,0x44,0,0,0x13,0x4c,0x05),3200);equal(t,Telemetry.STEER_TORQUE,2190*0.01f-20.48f,3200);
        // CGW1 body: driver door (byte1 bit0) and wiper speed (byte3) from the 10/30 action-tagged captures.
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0,0,0,0),3300);equal(t,Telemetry.DOOR_DRIVER,0,3300);equal(t,Telemetry.WIPER,0,3300);
        t.hscanPd(0xc7,0x01,b(0x03,0x05,0x61,0x00,0,0,0,0),3301);equal(t,Telemetry.DOOR_DRIVER,1,3301);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x01,0,0,0,0),3302);equal(t,Telemetry.WIPER,1,3302);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x02,0,0,0,0),3303);equal(t,Telemetry.WIPER,2,3303);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x81,0xe0,0,0,0),3304);equal(t,Telemetry.WIPER,1,3304);
        equal(t,Telemetry.DOOR_PASSENGER,0,3304);equal(t,Telemetry.TRUNK,0,3304);equal(t,Telemetry.HOOD,0,3304);
        t.hscanPd(0xc7,0x01,b(0x03,0x14,0x63,0x80,0xe8,0,0,0),3305);equal(t,Telemetry.DOOR_PASSENGER,1,3305);
        equal(t,Telemetry.TRUNK,1,3305);equal(t,Telemetry.HOOD,1,3305);equal(t,Telemetry.DOOR_DRIVER,0,3305);equal(t,Telemetry.WIPER,0,3305);
        check("OPEN".equals(Telemetry.label(Telemetry.HOOD,1))&&"CLOSED".equals(Telemetry.label(Telemetry.DOOR_DRIVER,0))&&"HIGH".equals(Telemetry.label(Telemetry.WIPER,2)),"closure and wiper labels");
        // Turn signals (action-tagged): CGW1 byte2 bit3 left, byte7 bit6 right.
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0,0,0,0x00),3306);equal(t,Telemetry.TURN_LEFT,0,3306);equal(t,Telemetry.TURN_RIGHT,0,3306);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x69,0x00,0,0,0,0x00),3307);equal(t,Telemetry.TURN_LEFT,1,3307);equal(t,Telemetry.TURN_RIGHT,0,3307);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0,0,0,0x40),3308);equal(t,Telemetry.TURN_RIGHT,1,3308);equal(t,Telemetry.TURN_LEFT,0,3308);
        check("ON".equals(Telemetry.label(Telemetry.TURN_LEFT,1))&&"OFF".equals(Telemetry.label(Telemetry.TURN_RIGHT,0)),"turn-signal labels");
        // Headlamps: CGW1 byte3 bit7 HeadLampLow (on 0x80, off 0x00 in the 10/30 capture); the wiper keeps bits 0-2.
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x80,0,0,0,0x00),3309);equal(t,Telemetry.HEAD_LAMP,1,3309);equal(t,Telemetry.WIPER,0,3309);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x81,0,0,0,0x00),3310);equal(t,Telemetry.HEAD_LAMP,1,3310);equal(t,Telemetry.WIPER,1,3310);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0,0,0,0x00),3311);equal(t,Telemetry.HEAD_LAMP,0,3311);
        check("ON".equals(Telemetry.label(Telemetry.HEAD_LAMP,1)),"headlamp label");
        // Lamp switch bits (11/02 capture): byte4 bit6 parking / bit7 head -> tail lit; byte4 bit0 high beam.
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0x00,0,0,0x00),3312);equal(t,Telemetry.TAIL_LAMP,0,3312);equal(t,Telemetry.HIGH_BEAM,0,3312);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x00,0x40,0,0,0x00),3313);equal(t,Telemetry.TAIL_LAMP,1,3313);equal(t,Telemetry.HEAD_LAMP,0,3313);equal(t,Telemetry.HIGH_BEAM,0,3313);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x80,0x80,0,0,0x00),3314);equal(t,Telemetry.HEAD_LAMP,1,3314);equal(t,Telemetry.TAIL_LAMP,1,3314);equal(t,Telemetry.HIGH_BEAM,0,3314);
        t.hscanPd(0xc7,0x01,b(0x03,0x04,0x61,0x80,0x81,0,0,0x00),3315);equal(t,Telemetry.HEAD_LAMP,1,3315);equal(t,Telemetry.TAIL_LAMP,1,3315);equal(t,Telemetry.HIGH_BEAM,1,3315);
        // JSN-only slots are not decoded by the PD path.
        t.hscanPd(0xc7,0x07,b(0,0,74,64,31,0,0,0),1000);check(!t.sample(Telemetry.BAT_SOC,1000).seen,"JSN BAT11 slot ignored on PD");
        // Clutch pedal for the 6MT race cell: EMS12 CLU_ACK byte3 bit7, shown as received (IN pressed / OUT released).
        t.hscanPd(0xc7,0x09,b(0,0xaf,0,0x8c,0,0,0,0x10),3400);equal(t,Telemetry.CLUTCH,1,3400);
        t.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),3401);equal(t,Telemetry.CLUTCH,0,3401);
        check("IN".equals(Telemetry.label(Telemetry.CLUTCH,1))&&"OUT".equals(Telemetry.label(Telemetry.CLUTCH,0)),"clutch label");
        // OBD-II mode 01 live PIDs via the active poller (2026-11-02 probe): ambient, fuel level, catalyst temp, absolute load.
        t.obd(0x46,0x42,0,3400);equal(t,Telemetry.AMBIENT,26,3400);
        t.obd(0x2f,0x7f,0,3401);check(Math.abs(t.sample(Telemetry.FUEL_LEVEL,3401).value-49.8f)<0.5f,"fuel level ~50%");
        t.obd(0x3c,0x0b,0x54,3402);check(Math.abs(t.sample(Telemetry.CAT_TEMP,3402).value-250f)<1f,"catalyst temp ~250 C");
        t.obd(0x43,0x00,0x31,3403);check(Math.abs(t.sample(Telemetry.ABS_LOAD,3403).value-19.2f)<0.5f,"absolute load ~19%");
        t.obd(0x0b,new byte[]{0x67},3404);check(t.boostCheck(3404).startsWith("MAP 103 kPa"),"MAP 01 0B kept for the boost-scale line: "+t.boostCheck(3404));
        check(Telemetry.LABELS.length==Telemetry.UNITS.length&&Telemetry.LABELS.length==Telemetry.BAT_REF+1,"label/unit tables cover the added signals");
        // Engine lamp from OBD 01 PID 01 A bit 7 (the tm_hscan "MIL" is every ECU's warnings ORed and flickered on a 1.4T).
        {Telemetry m=new Telemetry();check(!m.sample(Telemetry.MIL,1000).valid,"MIL unknown before any 01 01 reply");
        m.obd(0x01,new byte[]{0x00,0x07,(byte)0xe5,0x00},1000);check(!m.sample(Telemetry.MIL,1000).valid,"one reply alone does not decide the MIL");
        m.obd(0x01,new byte[]{0x00,0x07,(byte)0xe5,0x00},6000);check(m.sample(Telemetry.MIL,6000).valid&&m.sample(Telemetry.MIL,6000).value==0,"two off replies: MIL OK");
        m.obd(0x01,new byte[]{(byte)0x81,0x07},11000);check(m.sample(Telemetry.MIL,11000).value==0,"one on reply between offs does not light it");
        m.obd(0x01,new byte[]{0x00,0x07},16000);m.obd(0x01,new byte[]{(byte)0x81,0x07},21000);m.obd(0x01,new byte[]{0x00,0x07},26000);
        check(m.sample(Telemetry.MIL,26000).value==0,"alternating replies keep the lamp steady");
        m.obd(0x01,new byte[]{(byte)0x81,0x07},31000);m.obd(0x01,new byte[]{(byte)0x81,0x07},36000);check(m.sample(Telemetry.MIL,36000).value==1,"two on replies in a row light it");
        check(!m.sample(Telemetry.MIL,36000+Telemetry.STALE_MS).valid,"no reply for STALE_MS: unknown (dark), not on");
        byte[] q={0x01,0x01};check(!ObdSchedule.positive(new byte[]{0x7f,0x01,0x12},q)&&!ObdSchedule.positive(new byte[]{0x41,0x00,(byte)0xbe},q),"a refusal or another PID is no MIL answer");
        check(ObdSchedule.standard().match(0x26,new byte[]{0x41,0x01,(byte)0x81,0,0,0})==null,"a transmission reply is not taken for the engine MIL");}
        // tm_hscan_service read-only values (telematics): engine warning lamp and the run / idle / drive seconds.
        t.tm(Telemetry.MIL,1,true,3420);check("WARN".equals(Telemetry.label(Telemetry.MIL,t.sample(Telemetry.MIL,3420).value)),"MIL WARN when lit");
        check("OK".equals(Telemetry.label(Telemetry.MIL,0))&&com.veloster.vehicle.Tiles.level(Telemetry.MIL,1)==2&&com.veloster.vehicle.Tiles.level(Telemetry.MIL,0)==0,"MIL OK / red when lit");
        t.tm(Telemetry.ENGINE_RUNTIME,985,true,3421);check("16:25".equals(Telemetry.label(Telemetry.ENGINE_RUNTIME,t.sample(Telemetry.ENGINE_RUNTIME,3421).value)),"run time 985 s = 16:25");
        check("1:00:00".equals(Telemetry.timeLabel(3600))&&"0:16".equals(Telemetry.timeLabel(16)),"timeLabel M:SS and H:MM:SS");
        // diesel DPF PIDs (J1979-DA): a support byte first, only marked fields published; other PIDs fall through
        t.obd(0x7a,new byte[]{0x07,0x05,(byte)0xdc,0,0,0,0},3410);check(Math.abs(t.sample(Telemetry.DPF_DP,3410).value-15f)<0.01f,"DPF delta pressure 1500 x 0.01 = 15 kPa");
        t.obd(0x7a,new byte[]{0x07,(byte)0xff,(byte)0x9c,0,0,0,0},3411);check(Math.abs(t.sample(Telemetry.DPF_DP,3411).value+1f)<0.01f,"delta pressure is signed (-1 kPa)");
        t.obd(0x7c,new byte[]{0x03,0x19,0x64,0,0,0,0,0,0},3412);check(Math.abs(t.sample(Telemetry.DPF_TEMP,3412).value-610f)<0.1f,"DPF inlet temperature 6500/10-40 = 610 C");
        t.obd(0x7c,new byte[]{0x02,0,0,0x0f,(byte)0xa0,0,0,0,0},3413);check(Math.abs(t.sample(Telemetry.DPF_TEMP,3413).value-360f)<0.1f,"outlet temperature when only the outlet is supported");
        t.obd(0x8b,new byte[]{0x11,0x01,(byte)0x80,0,0,0,0},3414);
        check(t.sample(Telemetry.DPF_REGEN,3414).value==1&&Math.abs(t.sample(Telemetry.DPF_TRIGGER,3414).value-50.2f)<0.2f,"regeneration active, trigger ~50 %");
        check("REGEN".equals(Telemetry.label(Telemetry.DPF_REGEN,1)),"regeneration label");
        // distance since the last regeneration (counted from the odometer where one ended) and the ECU average
        {Telemetry k=new Telemetry();k.hscanPd(0xc7,0x03,b(0x40,0xe2,0x01,0x00),3420);   // odometer 12345.6 km
        k.obd(0x8b,new byte[]{0x51,0x01,0x40,0,0,0x01,(byte)0xe0},3421);check(!k.sample(Telemetry.DPF_SINCE_KM,3421).valid&&k.sample(Telemetry.DPF_AVG_KM,3421).value==480,"regenerating: no since-km yet, average 480 km");k.dpfRegenJudged(1);
        k.obd(0x8b,new byte[]{0x51,0x00,0x05,0,0,0x01,(byte)0xe0},3422);k.dpfRegenJudged(0);k.obd(0x8b,new byte[]{0x51,0x00,0x05,0,0,0x01,(byte)0xe0},3422);check(Math.abs(k.dpfRegenEnd()-12345.6f)<0.05f&&k.sample(Telemetry.DPF_SINCE_KM,3422).value==0,"the end of a regeneration starts the count");
        k.hscanPd(0xc7,0x03,b(0x74,0xe2,0x01,0x00),3423);k.obd(0x8b,new byte[]{0x51,0x00,0x06,0,0,0x01,(byte)0xe0},3424);
        check(Math.abs(k.sample(Telemetry.DPF_SINCE_KM,3424).value-5.2f)<0.05f,"5.2 km since the regeneration ended");
        Telemetry r=new Telemetry();r.dpfRegenEnd(12340.7f);r.hscanPd(0xc7,0x03,b(0x40,0xe2,0x01,0x00),3425);r.obd(0x8b,new byte[]{0x11,0x00,0x05,0,0,0,0},3426);
        check(Math.abs(r.sample(Telemetry.DPF_SINCE_KM,3426).value-4.9f)<0.05f,"a saved end point carries over a restart");}
        // the ECU's own distance beats the odometer count from the last regeneration the app saw (one it missed: 500 km against the
        // ECU's 20), until the ECU has not answered for STALE_MS
        {Telemetry k=new Telemetry();k.dpfRegenEnd(11845.6f);long ms=3500;
        for(int i=0;i<200;i++){ms+=80;k.hscanPd(0xc7,0x0c,b(0,0,0,0,0,0,0,0),ms);k.hscanPd(0xc7,0x08,b(0,0,0,0x0c,0,0,0,0),ms);}   // no spark timing: a diesel
        check(k.profile().fuel==VehicleProfile.Fuel.DIESEL,"a diesel");
        k.hscanPd(0xc7,0x03,b(0x40,0xe2,0x01,0x00),ms);k.hscanPd(0xc7,0x0e,b(0,52,0,0,10,0,0,0),ms);
        check(Math.abs(k.sample(Telemetry.DPF_SINCE_KM,ms).value-500)<.05f,"no ECU distance yet: the count");
        byte[][] ecu={new byte[56],new byte[57],new byte[38]};int[] id={Telemetry.DID_DPF,Telemetry.LID_DPF,Telemetry.DID_DPF2},pos={47,55,36};
        for(int i=0;i<3;i++){ecu[i][pos[i]]=0x4e;ecu[i][pos[i]+1]=0x20;k.obd(id[i],ecu[i],ms);   // 20,000 m
            k.hscanPd(0xc7,0x0e,b(0,52,0,0,10,0,0,0),ms+80);check(k.sample(Telemetry.DPF_SINCE_KM,ms+80).value==20,"the ECU's 20 km stay over the next EMS19 frame: "+k.sample(Telemetry.DPF_SINCE_KM,ms+80).value);
            ms+=Telemetry.STALE_MS;k.hscanPd(0xc7,0x03,b(0x40,0xe2,0x01,0x00),ms);k.hscanPd(0xc7,0x0e,b(0,52,0,0,10,0,0,0),ms);
            check(Math.abs(k.sample(Telemetry.DPF_SINCE_KM,ms).value-500)<.05f,"the ECU silent for STALE_MS: the count again");}}
        {Telemetry dpf0=new Telemetry();dpf0.obd(0x8b,new byte[]{0x00,0x01,(byte)0x80,0,0,0,0},3415);
        check(!dpf0.sample(Telemetry.DPF_REGEN,3415).valid&&!dpf0.sample(Telemetry.DPF_TRIGGER,3415).valid,"unsupported fields stay unpublished");
        dpf0.obd(0x2f,new byte[]{0x7f},3416);check(Math.abs(dpf0.sample(Telemetry.FUEL_LEVEL,3416).value-49.8f)<0.5f,"single-byte PIDs still decode through the byte[] path");}
        // 7DCT clutch temperatures from TCU 22 01A4 (our car, 11 min, reversing): u16 0x0031 / 0x0044 is °C as is -> odd 49 / even 68 C
        // (the earlier x2-40 read 116 / 126 against a DAG3's 80 / 87 on the same car)
        {Telemetry k=new Telemetry();byte[] r=hex("62 01 A4 FF FF E0 00 14 02 00 26 00 FE 94 1B 9E BD C3 14 94 08 F6 C4 10 02 03 0E 0E F0 FC C0 FF 00 31 00 44 00");
        k.obd(Telemetry.DID_CLUTCH,java.util.Arrays.copyOfRange(r,3,r.length),3430);
        check(k.sample(Telemetry.CLUTCH_ODD,3430).value==49&&k.sample(Telemetry.CLUTCH_EVEN,3430).value==68,"DCT clutch temperatures odd 49 / even 68 C");
        k.obd(Telemetry.DID_CLUTCH,new byte[10],3431);check(k.sample(Telemetry.CLUTCH_ODD,3431).value==49,"a short reply leaves them alone");
        byte[] na=java.util.Arrays.copyOfRange(r,3,r.length);na[29]=na[30]=na[31]=(byte)0xFF;na[30]=(byte)0xFE;na[32]=(byte)0xFE;
        k.obd(Telemetry.DID_CLUTCH,na,3432);check(!k.sample(Telemetry.CLUTCH_ODD,3432).valid&&!k.sample(Telemetry.CLUTCH_EVEN,3432).valid,"FF FE (no value) reads as none, not 65534 C");}
        // tyre temperatures from BCM 22 C00B (a PD, parked after a drive): four wheels of [pressure, temperature + 50, 01, 00] after FFFF0000
        {Telemetry k=new Telemetry();byte[] r=hex("62 C0 0B FF FF 00 00 AE 46 01 00 AD 46 01 00 AD 42 01 00 AD 42 01 00");
        k.obd(Telemetry.DID_TIRE,java.util.Arrays.copyOfRange(r,3,r.length),3435);
        check(k.sample(Telemetry.TIRE_TEMP_FL,3435).value==20&&k.sample(Telemetry.TIRE_TEMP_FR,3435).value==20
            &&k.sample(Telemetry.TIRE_TEMP_RL,3435).value==16&&k.sample(Telemetry.TIRE_TEMP_RR,3435).value==16,"tyre temperatures 20 / 20 / 16 / 16 C");
        byte[] w=java.util.Arrays.copyOfRange(r,3,r.length);w[5+4*2]=0;w[5+4*3]=(byte)0xFF;   // a sensor that has not reported: 00 or FF
        Telemetry z=new Telemetry();z.obd(Telemetry.DID_TIRE,w,3436);
        check(z.sample(Telemetry.TIRE_TEMP_FL,3436).valid&&!z.sample(Telemetry.TIRE_TEMP_RL,3436).valid&&!z.sample(Telemetry.TIRE_TEMP_RR,3436).valid,"an unreported wheel stays unpublished");
        byte[] q=java.util.Arrays.copyOfRange(r,3,r.length);q[5+4*2]=(byte)(50+31);q[5+4*3]=(byte)(50+32);Telemetry y=new Telemetry();y.obd(Telemetry.DID_TIRE,q,3436);
        check(y.sample(Telemetry.TIRE_TEMP_RR,3436).value==31&&y.sample(Telemetry.TIRE_TEMP_RL,3436).value==32,"the third wheel is the rear right, the fourth the rear left");
        k.obd(Telemetry.DID_TIRE,new byte[10],3437);check(k.sample(Telemetry.TIRE_TEMP_FL,3437).value==20,"a short reply leaves them alone");}
        // TCU 22 01A7 (our car, 2026-11-12, 55 data bytes): the old candidates C / D / E and the moving raw words;
        // none is the clutch life, so 01A7 fills no slot
        {byte[] r=hex("62 01 A7 FF FF FF E0 02 00 D2 FF 2B FF 30 00 00 00 00 00 00 00 00 FF 2B 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 36 24 00 AB 00 AB 03 E0 05 2E FF 83 FF 83 03 5A 01 7E");
            byte[] d=java.util.Arrays.copyOfRange(r,3,r.length);
            Telemetry k=new Telemetry();k.obd(Telemetry.DID_TCU_LIFE,d,3438);String[] c=Telemetry.dctCand;
            check(c!=null&&c.length==5&&c[0].equals("99.2 / 85.8")&&c[1].equals("78.7 / 79.2")&&c[2].equals("43.0 / 48.0")
                &&c[3].equals("00D2 FF2B FF30 0000 0000 0000 0000 FF2B")&&c[4].equals("00AB 00AB 03E0 052E FF83 FF83 035A 017E")&&Telemetry.dctAt==3438,
                "DCT 01A7 candidates: "+java.util.Arrays.toString(c));
            check(Telemetry.dctCandidates(new byte[10])==null,"a short reply gives no candidates");
            byte[] q=d.clone();q[43]=0x04;q[44]=0x00;check(Telemetry.dctCandidates(q)[0].equals("— / 85.8"),"over 100 shows a dash");
            // the other owners' card photos (2026-12-10): FF2F FF2F .. 0510 07A3 0561 072E -> C dashes, D 79.1, E 47 (a scanner read 63.9 / 75.0)
            q=d.clone();q[7]=q[9]=(byte)0xFF;q[8]=q[10]=0x2F;q[43]=0x05;q[44]=0x10;q[51]=0x05;q[52]=0x61;
            check(Telemetry.dctCandidates(q)[0].equals("— / —")&&Telemetry.dctCandidates(q)[1].equals("79.1 / 79.1")&&Telemetry.dctCandidates(q)[2].equals("47.0 / 47.0"),"the 63.9 / 75.0 owner's card");
            check(!k.sample(Telemetry.DCT_LIFE_ODD,3438).seen&&!k.sample(Telemetry.DCT_LIFE_LOW,3438).seen,"01A7 is not the clutch life");
            check(Telemetry.DCT_LIFE_KNOWN&&Tiles.available(Telemetry.DCT_LIFE_LOW,VehicleProfile.PETROL_DCT)&&!Tiles.available(Telemetry.DCT_LIFE_LOW,VehicleProfile.PETROL_MT)&&!Tiles.available(Telemetry.RETIRED_77,VehicleProfile.PETROL_DCT),"life slots listed on a DCT only");
            Tiles.picked[Tiles.CLASSIC][0]=Telemetry.DCT_LIFE_LOW;check(Tiles.signal(Tiles.CLASSIC,0,VehicleProfile.PETROL_DCT)==Telemetry.DCT_LIFE_LOW&&Tiles.signal(Tiles.CLASSIC,0,VehicleProfile.PETROL_MT)==Tiles.defaults(Tiles.CLASSIC,VehicleProfile.PETROL_MT)[0],"a tile that picked the life: on a 6MT its default");Tiles.picked[Tiles.CLASSIC][0]=-1;
            check(Tiles.text(Telemetry.DCT_LIFE_ODD,77.777f).equals("77.8")&&"%".equals(Tiles.unit(Telemetry.DCT_LIFE_LOW)),"one decimal");}
        // TCU 22 01A9, the clutch life (12-22): 24 / 15 where a dealer scanner read 77.8 / 86.1, a new clutch 0 / 0, 39 / 33 (a DAG3+ 63 / 69), 54 / 36
        {int[][] raw={{24,15},{0,0},{39,33},{54,36},{108,0}};String[][] want={{"77.8","86.1"},{"100.0","100.0"},{"63.9","69.4"},{"50.0","66.7"},{"0.0","100.0"}};
            for(int i=0;i<raw.length;i++){Telemetry k=new Telemetry();check(!k.sample(Telemetry.DCT_LIFE_ODD,3439).valid,"no answer: no value");
                k.obd(Telemetry.DID_TCU_F,new byte[]{(byte)raw[i][0],(byte)raw[i][1]},3439);Telemetry.Sample o=k.sample(Telemetry.DCT_LIFE_ODD,3440),e=k.sample(Telemetry.DCT_LIFE_EVEN,3440),l=k.sample(Telemetry.DCT_LIFE_LOW,3440);
                check(o.valid&&e.valid&&l.valid&&Tiles.text(Telemetry.DCT_LIFE_ODD,o.value).equals(want[i][0])&&Tiles.text(Telemetry.DCT_LIFE_EVEN,e.value).equals(want[i][1])&&l.value==Math.min(o.value,e.value),"clutch life "+raw[i][0]+" / "+raw[i][1]+": "+o.value+" / "+e.value);}
            Telemetry k=new Telemetry();k.obd(Telemetry.DID_TCU_F,new byte[]{109,36},3439);
            check(!k.sample(Telemetry.DCT_LIFE_ODD,3440).valid&&k.sample(Telemetry.DCT_LIFE_EVEN,3440).valid&&!k.sample(Telemetry.DCT_LIFE_LOW,3440).valid,"over 108: a dash, not 0 %");
            k.obd(Telemetry.DID_TCU_F,new byte[]{(byte)0xFF,(byte)0xFF},3440);check(!k.sample(Telemetry.DCT_LIFE_EVEN,3440).valid,"FF FF: a dash");
            k.obd(Telemetry.DID_TCU_F,new byte[]{0x36,0x24},4000);k.obd(Telemetry.DID_TCU_F,new byte[1],5000);k.obd(Telemetry.DID_TCU_F,new byte[0],5000);
            check(Tiles.text(Telemetry.DCT_LIFE_ODD,k.sample(Telemetry.DCT_LIFE_ODD,5000).value).equals("50.0"),"a short 01A9 keeps the last value");
            check(k.sample(Telemetry.DCT_LIFE_ODD,4000+620000).valid&&!k.sample(Telemetry.DCT_LIFE_ODD,4000+900000).valid,"asked every 300 s: two misses kept, three a dash");
            Telemetry.transPick=VehicleProfile.Trans.AT;try{Telemetry auto=new Telemetry();auto.obd(Telemetry.DID_TCU_F,new byte[]{0,0},3439);check(!auto.sample(Telemetry.DCT_LIFE_ODD,3440).valid,"not a DCT: no clutch life");}finally{Telemetry.transPick=null;}}
        // Hyundai diesel DPF block 22 ED03 (OBDb layout): 35 -> 15.1 kPa, 58 -> 372 C upstream, 123 400 m since the regeneration
        {Telemetry k=new Telemetry();byte[] e=new byte[56];e[36]=35;e[38]=58;e[45]=0;e[46]=1;e[47]=(byte)0xE2;e[48]=0x08;
        k.obd(Telemetry.DID_DPF,e,3440);
        check(Math.abs(k.sample(Telemetry.DPF_DP,3440).value-15.1f)<0.05f&&Math.abs(k.sample(Telemetry.DPF_TEMP,3440).value-372.2f)<0.1f
            &&Math.abs(k.sample(Telemetry.DPF_SINCE_KM,3440).value-123.4f)<0.01f,"ED03 delta pressure, temperature, distance since regeneration");
        k.obd(Telemetry.DID_DPF,new byte[40],3441);check(k.sample(Telemetry.DPF_DP,3441).value>15,"a short ED03 reply leaves them alone");
        byte[] f=new byte[40];f[35]=0x04;f[36]=0x79;f[37]=(byte)0x82;k.obd(Telemetry.DID_DPF2,f,3442);   // 62 E0 F1 from the DAG3 drive
        check(Math.abs(k.sample(Telemetry.DPF_SINCE_KM,3442).value-293.25f)<0.01f,"E0F1 bytes 34..37: 293.25 km since regeneration");
        check(Math.abs(k.sample(Telemetry.DPF_TEMP,3442).value-(58*4.7098f+99))<0.1f,"ED03 answered just now: its temperature stays");
        check(Math.abs(k.sample(Telemetry.EGT_CAT,3442).value-99)<0.1f,"ED03 [37] is the catalyst-side temperature (0 -> 99 C)");
        f[16]=0x4C;f[17]=(byte)0x82;k.obd(Telemetry.DID_DPF2,f,3442);   // 2026-11-09: 19,586 at 2,186 rpm; read as K/16 it was 951 C while the DAG3 showed 131 C
        check(Math.abs(k.sample(Telemetry.EGT_CAT,3442).value-99)<0.1f,"E0F1 16..17 (about 8 x rpm) is not read as a temperature");
        // the same block over KWP 21 03 (OBDb): byte 46 exhaust temperature x4.7098 + 99, 53..56 metres since the regeneration
        byte[] w=new byte[57];w[46]=58;w[54]=(byte)0x01;w[55]=(byte)0xe2;w[56]=0x40;   // 123 456 m
        k.obd(Telemetry.LID_DPF,w,3443);
        check(Math.abs(k.sample(Telemetry.DPF_TEMP,3443).value-(58*4.709803922f+99))<0.01f&&Math.abs(k.sample(Telemetry.DPF_SINCE_KM,3443).value-123.456f)<0.01f,"21 03 exhaust temperature and distance since regeneration");
        // 22 ED1D soot (OBDb Kia-Ceed 2018): u16 at data 4..5 x256/65535 -> 0x1000 = 16.0 g; the soot leads the DPF tile
        k.obd(Telemetry.DID_SOOT,new byte[]{0,0,0,0,0x10,0x00,0,0},3442);check(Math.abs(k.sample(Telemetry.DPF_SOOT,3442).value-16f)<0.01f,"ED1D soot 16.0 g");
        check(com.veloster.vehicle.Tiles.dpfLead(16,Float.NaN,15)==Telemetry.DPF_SOOT&&com.veloster.vehicle.Tiles.dpfLead(Float.NaN,40,15)==Telemetry.DPF_TRIGGER&&com.veloster.vehicle.Tiles.dpfLead(Float.NaN,Float.NaN,15)==Telemetry.DPF_DP,"DPF lead: soot, trigger, pressure");}
                {   // values read from hscan since 2026-11-08 (bytes and ranges from our petrol and diesel drive logs)
            Telemetry hv=new Telemetry();
            hv.hscanPd(0xc7,0x14,b(0,0,0,104,0,0,0,0),1000);check(Math.abs(hv.sample(Telemetry.AMBIENT,1000).value-12f)<0.01f,"outside temperature byte3 x0.5-40 (104 -> 12 C)");
            hv.obd(0x46,60,0,1500);check(Math.abs(hv.sample(Telemetry.AMBIENT,1500).value-12f)<0.01f,"OBD 01 46 yields once hscan gives the temperature");
            hv.hscanPd(0xc7,0x14,b(0,0,0,255,0,0,0,0),2000);check(!hv.sample(Telemetry.AMBIENT,2000).valid,"outside temperature 255 = none");
            Telemetry o=new Telemetry();o.obd(0x46,60,0,1000);check(Math.abs(o.sample(Telemetry.AMBIENT,1000).value-20f)<0.01f,"without hscan the OBD temperature still shows");
            hv.hscanPd(0xc7,0x1c,b(0,0,0,0x60),3000);
            check(hv.sample(Telemetry.TCS,3000).value==0&&hv.sample(Telemetry.ESC,3000).value==0&&hv.sample(Telemetry.ABS,3000).value==0&&hv.sample(Telemetry.ESC,3000).valid,"stability switches: both on");
            hv.hscanPd(0xc7,0x1c,b(2,1,0,0x60),3100);check(hv.sample(Telemetry.TCS,3100).value==1&&hv.sample(Telemetry.ESC,3100).value==0,"02 01: TCS off, ESC still on");
            hv.hscanPd(0xc7,0x1c,b(2,2,0,0x60),3200);check(hv.sample(Telemetry.TCS,3200).value==1&&hv.sample(Telemetry.ESC,3200).value==1,"02 02: both off");
            hv.hscanPd(0xc7,0x1c,b(1,0,0,0x01),3300);check(hv.sample(Telemetry.ABS,3300).value==1,"byte0 bit0 is the ABS lamp");
            hv.hscanPd(0xc7,0x1c,b(255,255,255,255),3400);check(!hv.sample(Telemetry.TCS,3400).valid&&!hv.sample(Telemetry.ABS,3400).valid,"all FF = no data");
            check("OFF".equals(Telemetry.label(Telemetry.ESC,1))&&"ON".equals(Telemetry.label(Telemetry.TCS,0))&&"WARN".equals(Telemetry.label(Telemetry.ABS,1)),"switch labels");
            // tyre pressure units: byte1 = status | unit << 3
            hv.hscanPd(0xc7,0x20,b(0,0x01,33,33,33,34),4000);check(hv.sample(Telemetry.TPMS_FL,4000).value==33&&hv.sample(Telemetry.TPMS_RR,4000).value==34,"TPMS psi");
            hv.hscanPd(0xc7,0x20,b(0,0x09,44,44,44,46),4100);check(Math.abs(hv.sample(Telemetry.TPMS_FL,4100).value-44*0.7251887f)<0.01f,"TPMS in 5 kPa steps (44 -> 31.9 psi)");
            hv.hscanPd(0xc7,0x20,b(0,0x11,22,22,22,23),4200);check(Math.abs(hv.sample(Telemetry.TPMS_FL,4200).value-22*1.4503774f)<0.01f,"TPMS in 0.1 bar steps (22 -> 31.9 psi)");
            hv.hscanPd(0xc7,0x20,b(0,0x00,0,0,255,255),4300);check(!hv.sample(Telemetry.TPMS_FL,4300).valid,"TPMS status 0 = not yet reporting");
        }
        // ECU oil temperature (22 E001 data byte 34, x0.7435 - 49.2, settled 2026-11-24) and the N-mode oil / coolant reply on a PD.
        Telemetry o=new Telemetry();byte[] e=new byte[48];e[34]=(byte)0xBC;o.obd(Telemetry.DID_E001,e,5000);
        equal(o,Telemetry.OIL_ECU,90.58f,5000);
        e[34]=0;o.obd(Telemetry.DID_E001,e,5001);check(!o.sample(Telemetry.OIL_ECU,5001).valid,"E001 oil byte 00 withheld");
        o.obd(Telemetry.DID_E001,new byte[20],5002);check(!o.sample(Telemetry.OIL_ECU,5002).valid,"short E001 reply ignored");
        o.temperatures(b(0xa0,0xa0),6000);equal(o,1,80f,6000);   // no PD coolant yet: the N-mode reply is used (Veloster N)
        o.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),7000);float cool=o.sample(2,7000).value;
        o.temperatures(b(0x00,0xa2),7100);equal(o,2,cool,7100);check(!o.sample(1,7100).valid||o.sample(1,7100).value>0,"PD: N-mode oil 00 does not overwrite with -40");
        o.hscanPd(0xc7,0x1f,b(0,0,0x10,0,0,0,0,0),7150);check(o.sample(8,7150).valid,"PD gear 1 from the TCU frame");
        o.additional(new byte[41],7200);   // the N-mode app's NAdd request reply on our car (41 bytes)
        check(o.sample(8,7200).valid&&o.sample(8,7200).value==1,"PD: NAdd reply does not blank the gear (1/D flicker)");
        // The oil slot: the ECU's oil (E001) on every PD engine, and nothing else (no coolant under an oil name).
        Telemetry oi=new Telemetry();byte[] e1=new byte[48];e1[34]=(byte)0xBC;
        oi.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),10000);check(!oi.sample(1,10000).valid,"no E001 yet: no oil reading (not the coolant)");
        oi.obd(Telemetry.DID_E001,e1,10100);equal(oi,1,90.58f,10100);
        oi.hscanPd(0xc7,0x09,b(0,0xaf,0,0x0c,0,0,0,0x10),12000);equal(oi,1,90.58f,12000);   // EMS12 never overwrites it
        check("유온".equals(Telemetry.LABELS[1])&&"OIL".equals(com.veloster.vehicle.Tiles.caption(1)),"labelled 유온 / OIL");
        check(com.veloster.vehicle.Tiles.level(1,125)==1&&com.veloster.vehicle.Tiles.level(1,105)==0&&com.veloster.vehicle.Tiles.level(2,105)==1,"oil warnings at 120 / 130, coolant's at 100 / 110");
        dzb.obd(Telemetry.DID_E001,e1,50100);check(Math.abs(dzb.sample(1,50100).value-90.58f)<.01f,"a diesel takes the ECU's oil too");
        // Power / torque, the OEM N-mode formula: (EMS11 TQI_ACOR b1 - TQFR b5) % of EMS12 TQ_STND (mux 3, byte0 0xe3 on
        // our 10/29 captures = 35 x 10 = 350 N·m). Frame: 2072 rpm (0x2060), ACOR 0xb8 71.875 %, TQFR 0x05 1.953 %.
        Telemetry pw=new Telemetry();
        byte[] ems11=b(0,0xb8,0x60,0x20,0xb6,0x05,33,0);
        pw.hscanPd(0xc7,0x08,ems11,20000);check(!pw.sample(Telemetry.TORQUE,20000).valid&&!pw.sample(Telemetry.POWER,20000).valid,"no TQ_STND yet: no torque");
        pw.hscanPd(0xc7,0x09,b(0x23,0xaf,0,0x0c,0x11,0,0,0x10),20010);pw.hscanPd(0xc7,0x08,ems11,20020);check(!pw.sample(Telemetry.TORQUE,20020).valid,"EMS12 mux 0 is not TQ_STND");
        pw.hscanPd(0xc7,0x09,b(0xe3,0xaf,0,0x0c,0x11,0,0,0x10),20100);pw.hscanPd(0xc7,0x08,ems11,20200);
        float tq=(float)((71.875-1.953125)*350/100);equal(pw,Telemetry.TORQUE,tq,20200);
        equal(pw,Telemetry.POWER,(float)(tq*2072/716.2/9.81),20200);   // 244.7 N·m, 72.2 PS
        pw.hscanPd(0xc7,0x09,b(0x63,0xaf,0,0x0c,0x11,0,0,0x10),21000);pw.hscanPd(0xc7,0x08,ems11,21100);equal(pw,Telemetry.TORQUE,tq,21100);   // mux 1 keeps it
        pw.hscanPd(0xc7,0x08,ems11,23101);check(!pw.sample(Telemetry.TORQUE,23101).valid,"TQ_STND older than 3 s: torque withheld");
        pw.hscanPd(0xc7,0x09,b(0xe3,0xaf,0,0x0c,0x11,0,0,0x10),24000);
        pw.hscanPd(0xc7,0x08,b(0,0xb8,0,0,0xb6,0x05,0,0),24010);check(!pw.sample(Telemetry.TORQUE,24010).valid&&!pw.sample(Telemetry.POWER,24010).valid,"0 rpm hides torque and power");
        pw.hscanPd(0xc7,0x08,b(0,0xb8,0x60,0x04,0xb6,0x05,0,0),24020);check(!pw.sample(Telemetry.TORQUE,24020).valid,"cranking (280 rpm) hides them");
        pw.hscanPd(0xc7,0x08,b(0,0x0b,0x90,0x09,0x0b,0x0a,0,0),24030);equal(pw,Telemetry.TORQUE,0,24030);check(pw.sample(Telemetry.POWER,24030).value<0.2f,"idle 1.4 N·m reads 0 N·m (OEM 5.5 rule)");
        pw.hscanPd(0xc7,0x08,b(0,0,0x40,0x1f,0,0x05,40,0),24040);equal(pw,Telemetry.TORQUE,0,24040);equal(pw,Telemetry.POWER,0,24040);   // fuel cut: never negative
        pw.hscanPd(0xc7,0x08,b(0x80,0xb8,0x60,0x20,0xb6,0x05,33,0),24050);check(!pw.sample(Telemetry.TORQUE,24050).valid,"EMS11 F_SUB_TQI fault: withheld");
        pw.hscanPd(0xc7,0x08,b(0,0xff,0x60,0x20,0xb6,0x05,33,0),24060);check(!pw.sample(Telemetry.TORQUE,24060).valid,"ACOR 255 = none");
        pw.hscanPd(0xc7,0x09,b(0xff,0xaf,0,0x0c,0x11,0,0,0x10),24070);pw.hscanPd(0xc7,0x08,ems11,24080);check(!pw.sample(Telemetry.TORQUE,24080).valid,"TQ_STND 63 = none");
        pw.hscanPd(0xc7,0x09,b(0xe8,0xaf,0,0x0c,0x11,0,0,0x10),24090);pw.hscanPd(0xc7,0x08,b(0,0xfe,0x40,0x2d,0xfe,0x10,77,0),24100);
        equal(pw,Telemetry.TORQUE,(float)((254-16)*0.390625*400/100),24100);   // a diesel (400 N·m) at the byte's 99.2 % top: 372 N·m
        pw.clear();check(!pw.sample(Telemetry.TORQUE,24200).seen,"clear forgets TQ_STND");
        check(!Telemetry.noSource(Telemetry.POWER)&&!Telemetry.noSource(Telemetry.TORQUE),"power / torque offered on the PD");
        com.veloster.vehicle.OverviewLayout ov=new com.veloster.vehicle.OverviewLayout();
        check(ov.count()==20&&ov.grouped(Telemetry.POWER)&&ov.top(Telemetry.POWER)+ov.height(Telemetry.POWER)<=480,"overview: power + torque card fits the fourth row");
        System.out.println("PASS "+checks+" i30 PD HSCAN model checks");
    }
    private static byte[] hex(String h){String[] p=h.trim().split(" ");byte[] b=new byte[p.length];for(int i=0;i<p.length;i++)b[i]=(byte)Integer.parseInt(p[i],16);return b;}
}
