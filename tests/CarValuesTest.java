package com.veloster.vehicle;

/** Values that hang on the car (CarSpec): the i30 PD's exactly as always, another car's its own, "—" while not known. */
public final class CarValuesTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    static VirtualDyno.Result result(){VirtualDyno.Result r=new VirtualDyno.Result();r.ok=true;r.lo=PowerCurve.binOf(3000);r.n=20;r.a=new float[20];r.b=new float[20];r.ecu=new float[20];
        for(int i=0;i<20;i++){r.a[i]=60;r.b[i]=2000;}return r;}
    static float refuel(){FuelCheck f=new FuelCheck();f.level(20,1,100);f.level(80,2,100);f.level(80,3,100);return f.latest().litres;}
    static void car(String p){CarModel.use(p);VehicleProfile.follow();}
    static void pick(String id){for(CarSpec s:CarSpec.rows(CarModel.current().product))if(s.id.equals(id))CarSense.pick(s);VehicleProfile.follow();}
    public static void main(String[] a) throws Exception{
        VehicleProfile pet=VehicleProfile.PETROL_DCT,dsl=VehicleProfile.DIESEL_DCT;
        try{
            car("pd_kr");
            check(pet.redline==6500&&pet.shiftDefault==6000&&dsl.redline==4600&&dsl.shiftDefault==4200,"PD: redline and shift point as always");
            check(VirtualDyno.massKg==1480&&VirtualDyno.massDefault()==1480&&VirtualDyno.cda()==.66f&&VirtualDyno.tyreR()==.3175f,"PD: 휠 다이노 as always");
            check(Math.abs(refuel()-30)<.01f,"PD: 60 % of 50 L");
            check(ShiftGuide.step(0,pet,-100)==5900&&VirtualDyno.step(10)==1490,"PD: − / + from the default");

            // a car nothing is known about: no i30 value shown for it
            car("os_kr");
            check(pet.unknown(pet.redline)&&dsl.unknown(dsl.redline)&&pet.rpmText(pet.redline).equals("—"),"unknown: no redline");
            check(pet.unknown(ShiftGuide.target(0,pet)),"unknown: no shift point");
            Telemetry t=new Telemetry();t.hscanPd(0xc7,0x08,new byte[]{5,11,(byte)0xe0,0x5e,11,10,0,0x7f},1000);
            check(ShiftGuide.evaluate(t.snapshot(1000),ShiftGuide.target(0,pet),pet,1000).leds==0,"unknown: no shift lights");
            check(VirtualDyno.massKg==0&&VirtualDyno.massText().equals("—")&&result().peakPs(0,100)[0]==0&&VirtualDyno.matchK(result(),new float[PowerCurve.N],0)==-1,"unknown: no weight, no power");
            check(Float.isNaN(refuel()),"unknown: no litres");
            // − / + starts from the class's usual value, and the user's value then stands
            check(ShiftGuide.step(0,pet,100)==6100&&pet.redlineFrom()==6500&&VirtualDyno.step(-10)==1470,"unknown: − / + from the usual value");
            VehicleProfile.setRedline(6300);VirtualDyno.mass(1400);
            check(pet.redline==6300&&VirtualDyno.massKg==1400,"the user's");
            car("pd_kr");check(pet.redline==6300&&VirtualDyno.massKg==1400,"the user's stays when the car's own moves");
            VehicleProfile.setRedline(0);VirtualDyno.mass(0);check(pet.redline==6500&&VirtualDyno.massKg==1480,"기본값: the car's own");

            // 구성을 알아내면 그 차의 값, 그 전에는 모든 구성이 같은 값만
            car("ad_kr");CarSense.pick(null);CarSense.load("",null,null);VehicleProfile.follow();
            check(VirtualDyno.massKg==0&&pet.unknown(pet.redline)&&Float.isNaN(refuel())&&VirtualDyno.cda()==.59f,"AD, not told yet: the drag alone is every row's");
            pick("16t_mt");check(pet.redline==6500&&pet.shiftDefault==6000&&VirtualDyno.massKg==1450&&Math.abs(refuel()-30)<.01f,"AD 1.6T 6MT: its own");
            pick("16l_at");check(pet.unknown(pet.redline)&&VirtualDyno.massKg==1370&&Math.abs(refuel()-31.8f)<.01f,"AD LPi: 53 L, no redline");
            VirtualDyno.mass(1600);pick("16g_at");check(VirtualDyno.massKg==1600,"the user's weight over the car's");VirtualDyno.mass(0);check(VirtualDyno.massKg==1350,"기본값: this car's");
            car("js_kr");CarSense.pick(null);CarSense.load("",null,null);VehicleProfile.follow();check(Math.abs(refuel()-30)<.01f&&VirtualDyno.massKg==0&&pet.unknown(pet.redline),"JS, not told yet: 50 L in every row, the rest \"—\"");
            car("lffl_kr");pick("20t_at");check(Math.abs(refuel()-42)<.01f&&VirtualDyno.massKg==0,"LF 2.0T: 70 L, no weight");
            for(String p:new String[]{"ad_kr","js_kr","lffl_kr"})for(CarSpec s:CarSpec.rows(p)){car(p);CarSense.pick(s);check(!Float.isNaN(CarSpec.tankL())&&CarSpec.cda()>.5f&&CarSpec.tyreR()>.3f,p+" "+s.id);}
            car("adpe_kr");pick("16g_ivt");check(Math.abs(refuel()-47*.6f)<.01f&&VirtualDyno.massKg==1350&&pet.unknown(pet.redline),"AD facelift IVT: 47 L, its weight, no redline");
            pick("16t_dct");check(pet.redline==6500&&Float.isNaN(refuel())&&VirtualDyno.massKg==0,"AD facelift Sport: the engine's redline, no tank or weight two sources agree on");
            for(CarSpec s:CarSpec.rows("ig_kr")){car("ig_kr");pick(s.id);check(Float.isNaN(refuel())&&VirtualDyno.massKg==0&&pet.unknown(pet.redline),"IG "+s.id+": no tank, weight or redline two sources agree on");}
            CarSense.pick(null);
        }finally{CarModel.use("ad_kr");CarSense.pick(null);CarModel.use("pd_kr");VehicleProfile.setRedline(0);VirtualDyno.mass(0);}
        // the icon (owner 12-25, B): the activity opened by name everywhere is always there, one entry on out of the box, a picture for each
        String m = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/dashboard/AndroidManifest.xml")), java.nio.charset.StandardCharsets.UTF_8);
        check(m.contains("<activity android:name=\"com.veloster.dashboard.DashboardActivity\" android:exported=\"true\"") && !m.contains("Activity\" android:enabled=\"false\""), "DashboardActivity stays open by name");
        check(m.split("category.LAUNCHER", -1).length - 1 == CarModel.ICONS.length && m.split("<activity-alias", -1).length - 1 == CarModel.ICONS.length, "one launcher entry per icon");
        for (String k : CarModel.ICONS) {
            String at = m.substring(Math.max(0, m.indexOf("dashboard.Icon_" + k + "\"")), m.indexOf('>', Math.max(0, m.indexOf("dashboard.Icon_" + k + "\"")))), pic = "ic_launcher" + (k.equals("any") ? "" : "_" + k);
            check(at.contains("targetActivity=\"com.veloster.dashboard.DashboardActivity\"") && at.contains("@drawable/" + pic + "\"") && at.contains("enabled=\"" + k.equals("any") + "\"")
                && java.nio.file.Files.exists(java.nio.file.Paths.get("apps/dashboard/res/drawable-nodpi/" + pic + ".png")), "icon entry " + k);
        }
        String[][] icon = {{"pd_kr", "i30"}, {"ad_kr", "ad"}, {"adpe_kr", "ad"}, {"js_kr", "js"}, {"lffl_kr", "lf"}, {"ig_kr", "ig"}, {"ighev_kr", "any"}, {"lfflhev_kr", "any"}, {"jsn_kr", "any"}, {"os_kr", "any"}, {null, "any"}};
        for (String[] c : icon) check(CarModel.icon(c[0]).equals(c[1]), "icon of " + c[0]);
        System.out.println("CarValuesTest: "+checks+" checks passed");
    }
}
