package com.veloster.vehicle;

/** 변속 알림음 RPM (ShiftGuide.beepRpm, from upstream 342ebf7b): with the shift target until set, then the beep alone at its own rpm,
 *  inside the car's range. The engine tick's own path (CarEngine.onMain), which the dashboard and the floating window share. */
public final class ShiftBeepRpmTest {
    private static int checks;
    private static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    private static Telemetry.Sample sample(float v){return new Telemetry.Sample(v,true,true,true,false,0);}
    private static VehicleProfile p;private static long b0=1000000;
    /** A pull in 3rd, 50 rpm a tick: the rpm the beep sounds at (0 none), and in lit the one the shift lights call at. */
    private static int lit;
    private static int beepAt(int target){
        Telemetry m=new Telemetry();int at=0;lit=0;b0+=100000;
        for(int rpm=1500;rpm<=6900;rpm+=50){b0+=100;Telemetry.Sample[] s=m.snapshot(b0);
            s[0]=sample(rpm);s[7]=sample(60);s[8]=sample(3);
            CarEngine.CarState st=new CarEngine.CarState(b0,b0,s,p,target);CarEngine.onMain(st,0,ClusterPicker.OVERVIEW,new int[]{-1,-1,-1});
            if(st.cue.shift&&lit==0)lit=rpm;if(CarEngine.beep){check(at==0,"once a pull");at=rpm;}}
        return at;}
    public static void main(String[] a){
        try{
            p=VehicleProfile.PETROL_DCT;
            check(beepAt(0)==6000&&lit==6000&&beepAt(4500)==4500&&lit==4500,"not set: with the shift lights, wherever they are");
            ShiftGuide.beepRpm=3500;check(beepAt(0)==3500&&lit==6000,"before the lights, which stay");
            ShiftGuide.beepRpm=6300;check(beepAt(4000)==6300&&lit==4000,"after the lights");
            p=VehicleProfile.DIESEL_DCT;ShiftGuide.beepRpm=6300;check(beepAt(0)==4600&&lit==4200,"a petrol value on a diesel: its redline at most");
            ShiftGuide.beepRpm=2100;check(beepAt(0)==2100,"diesel: from 2100");
            p=VehicleProfile.PETROL_DCT;check(beepAt(0)==3000,"petrol: from 3000");
            VehicleProfile.setRedline(5200);ShiftGuide.beepRpm=6700;check(beepAt(0)==5200,"never past the user's redline");VehicleProfile.setRedline(0);
            check(ShiftGuide.beepStep(0,6000,p,-100)==5900&&ShiftGuide.beepStep(5900,6000,p,100)==6000&&ShiftGuide.beepStep(3000,6000,p,-100)==3000&&ShiftGuide.beepStep(0,p.shiftTop(),p,100)==0,"− / +: from the value shown; at the end nothing changes");
            // a car whose redline is not known: no lights and no beep with them, its own rpm still sounds
            int none=(int)p.maxRpm+1,was=p.shiftDefault;float red=p.redline;p.shiftDefault=none;p.redline=none;ShiftGuide.beepRpm=0;
            check(beepAt(0)==0&&lit==0,"redline not known: silent while it follows");
            check(ShiftGuide.beepStep(0,none,p,100)==6100,"− / + starts from the class's usual one");
            ShiftGuide.beepRpm=5000;check(beepAt(0)==5000&&lit==0,"set apart: it sounds, the lights stay off");p.shiftDefault=was;p.redline=red;
            System.out.println("PASS "+checks+" shift beep rpm checks");
        }finally{ShiftGuide.beepRpm=0;}
    }
}
