import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.CarOutlet;
import com.veloster.vehicle.GearRatios;
import com.veloster.vehicle.GearRpm;
import com.veloster.vehicle.RevMatch;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.VehicleProfile;
import com.veloster.vehicle.VehicleProfile.Trans;

/** Gear ratios of other cars (docs/GEAR_RATIOS_ko.md): the i30 PD's numbers stay as they were; another car shows a gear it has not
 *  driven only once two driven gears fit a known gearbox. Made-up drives. */
public final class GearTableTest {
    static int checks;
    static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
    static boolean near(float a,float b){return Math.abs(a-b)<=b*0.003f;}
    static VehicleProfile of(Trans t,boolean turbo){return VehicleProfile.of(VehicleProfile.Fuel.PETROL,t,turbo);}
    /** Gears driven for 3 s at 60 km/h, k: tyre and final drive. */
    static GearRatios drive(float[] box,float k,int... gears){
        GearRatios l=new GearRatios();long now=0;
        for(int g:gears)for(int i=0;i<=30;i++)l.update(now+=100,g,Math.max(1000,60*k*box[g-1]),60*k*box[g-1]<1000?1000/(k*box[g-1]):60,false);
        return l;
    }
    static void all(VehicleProfile p,GearRatios l,float[] box,float k,String m){for(int g=1;g<=box.length;g++)check(near(GearRpm.perKmh(p,l,g),k*box[g-1]),m+" gear "+g+": "+GearRpm.perKmh(p,l,g)+" / "+k*box[g-1]);}
    static void none(VehicleProfile p,GearRatios l,String m,int... gears){for(int g:gears)check(Float.isNaN(GearRpm.perKmh(p,l,g)),m+" gear "+g);}

    static final float[] D7G={3.643f*4.643f,2.174f*4.643f,1.826f*3.611f,1.024f*4.643f,.809f*4.643f,.854f*3.611f,.717f*3.611f},
        D7U={3.929f*4.294f,2.318f*4.294f,2.043f*3.174f,1.070f*4.294f,.822f*4.294f,.884f*3.174f,.721f*3.174f},
        M6={3.308f*4.467f,1.962f*4.467f,1.294f*4.467f,.976f*4.467f,.778f*4.467f,.633f*4.467f},
        M6GDI={3.615f*4.267f,1.955f*4.267f,1.370f*4.267f,1.036f*4.267f,.839f*4.267f,.727f*4.267f},
        A6G={4.4f,2.726f,1.834f,1.392f,1,.774f},A6M={4.212f,2.637f,1.8f,1.386f,1,.772f},A8={4.808f,2.901f,1.864f,1.424f,1.219f,1,.799f,.648f};

    public static void main(String[] a){
        try{
            VehicleProfile dct=of(Trans.DCT,true),mt=of(Trans.MT,true);
            // i30 PD: bit for bit the numbers before the other cars' tables (12-25), nothing learned or some
            CarModel.use("pd_kr");
            float[] was={16.913f,10.093f,6.594f,4.756f,3.754f,3.083f,2.591f},mr={3.308f,1.962f,1.294f,0.976f,0.778f,0.633f};
            for(int g=1;g<=7;g++){float x=GearRpm.perKmh(dct,null,g);check(x==8.1f*was[g-1]&&GearRpm.overall(dct,null,g,x)==x/8.1f,"PD DCT "+g);}
            for(int g=1;g<=6;g++){float x=GearRpm.perKmh(mt,null,g);check(x==8.1f*4.467f*mr[g-1]&&GearRpm.overall(mt,null,g,x)==x/8.1f,"PD MT "+g);}
            {GearRatios l=drive(D7G,8.4f,4,5);check(GearRpm.perKmh(dct,l,4)==l.perKmh(4)&&GearRpm.perKmh(dct,l,3)==8.1f*was[2],"PD: a driven gear its own, the rest the table as it is");}
            check(RevMatch.rpmIn(mt,null,60,3)==Telemetry.mtRpmIn(60,3)&&RevMatch.rpmIn(mt,null,60,3)==2800,"PD 6MT: 3rd at 60 km/h 2800");

            // Veloster JS: the 6MT is the 1.6 T-GDi's, at once; the DCT is on the 1.4 T-GDi too, so only what the car drove settles it
            CarModel.use("js_kr");
            for(int g=1;g<=6;g++)check(GearRpm.perKmh(mt,null,g)==8.1f*4.467f*mr[g-1],"JS 6MT "+g);
            none(dct,null,"JS DCT, nothing driven",1,4,7);none(dct,drive(D7G,8.1f,4),"JS DCT, one gear",1,3,5);
            check(near(GearRpm.perKmh(dct,drive(D7G,8.1f,4),4),8.1f*D7G[3]),"JS DCT: the driven gear itself");
            all(dct,drive(D7G,8.1f,3,4,5),D7G,8.1f,"JS 1.6T DCT");all(dct,drive(D7G,7.9f,4,6),D7G,7.9f,"JS on larger tyres");
            check(Math.abs(GearRpm.overall(dct,drive(D7G,7.7f,3,4,5),4,30)-D7G[3])<0.01f,"the ratio shown is the box's whatever the tyre");
            all(dct,drive(D7U,8.1f,4,6),D7U,8.1f,"a JS with the other DCT is told apart");
            none(dct,drive(D7G,8.1f,1,2),"1st and 2nd fit both boxes: the high gears stay open",5,6,7);
            check(!Float.isNaN(GearRpm.perKmh(dct,drive(D7G,8.1f,1,2),3)),"... 3rd is the same on both");

            // 아반떼 AD: 6AT, the final drive (3.270 / 3.065 by market) comes from the driving; the Sport's DCT and 6MT
            CarModel.use("ad_kr");
            VehicleProfile at=of(Trans.AT,false);
            for(float f:new float[]{3.270f,3.065f})all(at,drive(A6G,8.13f*f,2,3,4,5),A6G,8.13f*f,"AD 6AT, final "+f);
            check(Float.isNaN(GearRpm.overall(at,drive(A6G,26,2,3,4,5),4,36)),"an automatic's overall ratio: not known");
            {GearRatios l=drive(A6G,26,4,5,6);none(at,l,"4th to 6th fit every 6AT: 1st, 2nd open",1,2);}
            all(dct,drive(D7G,8.1f,4,5,6),D7G,8.1f,"AD Sport DCT");all(mt,drive(M6,8.1f,2,3,4),M6,8.1f,"AD Sport 6MT");
            none(mt,drive(M6GDI,8.1f,2,3),"AD 1.6 GDi 6MT: one source, never filled",1,4,5,6);
            none(of(Trans.IVT,false),drive(A6G,26,2,3),"IVT: no fixed ratios",1,2,3,4);

            // no box: a gear of its own only
            {float[] odd={14,9,6.9f,4.4f,3.9f,3.3f,2.4f};none(dct,drive(odd,8.1f,3,4,5),"an unknown DCT",1,2,6,7);}
            // LF 쏘나타's boxes (its car row comes with the LF's own work): 8AT 2.0T, 7DCT 1.6T, 6AT 2.4's
            all(of(Trans.DCT,true),drive(D7U,7.7f,3,4,5,6),D7U,7.7f,"LF 1.6T DCT");
            all(at,drive(A6M,22,2,3,4,5),A6M,22,"A6MF 6AT");
            VehicleProfile at8=of(Trans.AT,true);if(at8.topGear==8)all(at8,drive(A8,25,4,5,6,7),A8,25,"LF 2.0T 8AT");

            // a torque converter: a gear is learned locked only
            {GearRatios l=new GearRatios();long n=0;for(int i=0;i<100;i++)l.updateAt(n+=100,3,2600-i*8,40);   // slipping, the slip closing
                check(Float.isNaN(l.perKmh(3)),"slipping: not learned");
                for(int i=0;i<30;i++)l.updateAt(n+=100,3,1800+i*9,40+i*0.2f);check(near(l.perKmh(3),45),"locked, pulling away: learned "+l.perKmh(3));
                for(int i=0;i<5;i++)l.updateAt(n+=100,4,1700,45);check(Float.isNaN(l.perKmh(4)),"just shifted: not yet");}

            // the phone: another car's learned gears go out, the PD's do not (as before)
            java.util.Map<String,Object> ui=new java.util.HashMap<String,Object>();ui.put(GearRatios.KEY,"PETROL_AT:0,60");
            CarOutlet.config(ui,"ko");check("PETROL_AT:0,60".equals(cfg().get(GearRatios.KEY)),"AD: sent");
            CarModel.use("pd_kr");CarOutlet.config(ui,"ko");check(!cfg().containsKey(GearRatios.KEY),"PD: not sent");
        }catch(Exception e){throw new RuntimeException(e);}finally{CarModel.use("pd_kr");}
        System.out.println("PASS GearTableTest ("+checks+" checks)");
    }
    @SuppressWarnings("unchecked") static java.util.Map<String,Object> cfg() throws Exception{java.lang.reflect.Field f=CarOutlet.class.getDeclaredField("cfg");f.setAccessible(true);return (java.util.Map<String,Object>)f.get(null);}
}
