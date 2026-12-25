import com.veloster.vehicle.CarModel;
import com.veloster.vehicle.GearRatios;
import com.veloster.vehicle.GearRpm;
import com.veloster.vehicle.Telemetry;
import com.veloster.vehicle.Tiles;
import com.veloster.vehicle.VehicleProfile;

/** The car table (owner 12-22, item 398): the PD as before, the AD as a 시험 car on the PD's table, anything else 기록만;
 *  the 변속기 pick; no boost on a non-turbo car. Synthetic frames only. */
public final class CarModelTest {
    static int checks;
    static void check(boolean ok, String m) { checks++; if (!ok) throw new AssertionError(m); }
    static byte[] b(int... v) { byte[] r = new byte[v.length]; for (int i = 0; i < v.length; i++) r[i] = (byte) v[i]; return r; }
    /** Ignition timing, baro, then two boost frames (HscanPdTelemetryTest's idle numbers). */
    static Telemetry boosted() {
        Telemetry u = new Telemetry();
        u.hscanPd(0xc7, 0x0c, b(0, 0, 0, 0, 0, 0, 0x5e, 0), 999);
        u.hscanPd(0xc7, 0x0a, b(0xd8, 0x80, 0, 0x8e, 0, 0, 0, 0), 1001);
        u.hscanPd(0xc7, 0x0e, b(0x1d, 0x1d, 0x39, 0x2e, 0, 0, 0x80, 0), 1002);
        u.hscanPd(0xc7, 0x08, b(5, 11, 0x70, 0x17, 11, 10, 0, 0x7f), 1003);   // EMS11 rpm 1500 (over 2000 with no lever would read as a 6MT)
        return u;
    }
    public static void main(String[] a) {
        try {
            // the table
            CarModel pd = CarModel.of("pd_kr"), ad = CarModel.of("ad_kr"), js = CarModel.of("js_kr"), none = CarModel.of(null);
            check(pd.mode == CarModel.FULL && pd.decodes() && pd.turbo() && pd.trans == null, "pd_kr: full, detected gearbox, turbo");
            check(ad.mode == CarModel.TRIAL && ad.decodes() && !ad.turbo() && ad.trans == VehicleProfile.Trans.AT, "ad_kr: 시험, 6AT, no turbo");
            check(js.mode == CarModel.TRIAL && js.decodes() && js.turbo() && js.trans == null, "js_kr: 시험, 1.6 T, detected gearbox");
            check(none.mode == CarModel.RECORD && !none.decodes(), "others: 기록만");
            check(CarModel.current() == pd, "host default: the PD");
            check("ad_kr trial".equals(ad.tag()) && "js_kr trial".equals(js.tag()), "log tags");
            check("i30 PD".equals(pd.logo) && "AD".equals(ad.logo) && "JS".equals(js.logo) && "".equals(CarModel.of("jsn_kr").logo), "logo: the code only, AD / JS (owner 12-22)");
            check("".equals(none.logo) && "".equals(CarModel.of("nc18_kr").logo) && "nc18_kr".equals(CarModel.of("nc18_kr").name), "logo: an unknown car leaves it empty, 진단 shows the product");
            check("AD".equals(CarModel.of("adpe_kr").logo) && "아반떼 AD 후기형".equals(CarModel.of("adpe_kr").name) && CarModel.of("adpe_kr").mode == CarModel.RECORD, "AD PE: AD, still 기록만");

            // the Veloster N is another product with the upstream app: never the JS
            CarModel jsn = CarModel.of("jsn_kr"); check(jsn.mode == CarModel.RECORD && !jsn.decodes() && !jsn.asks() && "벨로스터 N".equals(jsn.name), "jsn_kr: 기록만");
            // slots: the PD's and the AD's as they are; the JS has CLU15 at 0x21 and EMS20 one later
            for (int f = 0; f < 256; f++) { check(pd.slot(f) == f && ad.slot(f) == f, "PD / AD slot " + f); check(js.slot(f) == (f == 0x21 ? -1 : f == 0x22 ? 0x21 : f), "JS slot " + f); }
            // requests and root: the PD, the AD as before; not the JS
            check(pd.asks() && !ad.asks() && !js.asks() && !none.asks(), "asks: the PD only"); check(pd.roots() && ad.roots() && !js.roots() && !none.roots() && !jsn.roots(), "roots: the AD can still take a patch off"); check(pd.battery() && !ad.battery() && js.battery() && !jsn.battery(), "battery");
            CarModel.bench = "js_kr"; CarModel.use("trek2"); check(CarModel.current() == js, "bench: shown as a JS"); CarModel.bench = null; CarModel.use("pd_kr"); check(CarModel.current() == pd, "bench off");
            CarModel.use("js_kr"); { Telemetry j = boosted(); check(j.sample(Telemetry.BOOST, 1003).valid && j.sample(0, 1003).value == 1500, "the JS shows boost and rpm");
                check(Tiles.defaults(Tiles.CLASSIC, j.profile())[2] == Telemetry.BOOST, "the JS keeps the boost tile"); }

            // the LF facelift (owner 12-25): Can2BLFFLMessage's slots, one PD slot each; 6AT and no boost until the car is recognised
            CarModel lf = CarModel.of("lffl_kr"); CarModel.use("lffl_kr");
            check(lf.mode == CarModel.TRIAL && lf.trans == VehicleProfile.Trans.AT && !lf.turbo() && "LF".equals(lf.logo) && lf.battery() && !lf.asks() && !lf.roots() && !lf.model3d(), "lffl_kr: 시험, 6AT, no turbo, no requests, no 3D");
            for (String h : new String[] {"lfflhev_kr", "lfflphev_kr", "lf_kr"}) check(CarModel.of(h).mode == CarModel.RECORD, h + ": 기록만");
            int[][] at = {{0x02, 0x02}, {0x08, 0x08}, {0x0e, 0x10}, {0x10, 0x12}, {0x11, 0x13}, {0x12, 0x14}, {0x14, 0x17}, {0x16, 0x19}, {0x18, 0x1b}, {0x19, 0x1c}, {0x1a, 0x1d}, {0x1c, 0x1f}, {0x1d, 0x20}, {0x1e, 0x0e}, {0x20, 0x16}, {0x21, 0x21}, {0x26, -1}, {0x28, -1}, {0xff, -1}};
            for (int[] s : at) check(lf.slot(s[0]) == s[1], "LF slot " + Integer.toHexString(s[0]));
            boolean[] had = new boolean[256]; for (int f = 0; f < 256; f++) { int s = lf.slot(f); if (s >= 0) { check(!had[s], "one LF slot for " + s); had[s] = true; } }
            { Telemetry l = boosted(); check(!l.sample(Telemetry.BOOST, 1003).valid && Tiles.defaults(Tiles.CLASSIC, l.profile())[2] == Telemetry.ENGINE_LOAD, "LF: load, not boost"); check(l.profile().topGear == 6, "LF: 6AT");
              check(Telemetry.mtGear(3000, 60) == 0, "LF: no gear from the PD's 6MT ratios"); check(Float.isNaN(GearRpm.perKmh(VehicleProfile.PETROL_DCT, null, 3)), "LF: no PD ratio table"); }
            { Telemetry l = new Telemetry(); l.hscanPd(0xc7, 0x1f, b(0, 0, 0x80, 0, 0, 0, 0, 0), 1004); check(l.sample(8, 1004).valid && l.sample(8, 1004).value == 8, "LF: the 2.0T's 8th gear");
              CarModel.use("pd_kr"); l = new Telemetry(); l.hscanPd(0xc7, 0x1f, b(0, 0, 0x80, 0, 0, 0, 0, 0), 1004); check(!l.sample(8, 1004).valid, "PD: no 8th gear, as before"); }
            CarModel.use("pd_kr");
            check(Telemetry.mtGear(3000, 60) > 0, "PD: the 6MT ratios as before");

            // the PD: exactly as before (the four shared profiles, boost shown)
            Telemetry t = boosted();
            check(t.profile() == VehicleProfile.PETROL_DCT, "the PD still detects the petrol 7DCT");
            check(t.sample(Telemetry.BOOST, 1003).valid, "the PD shows boost");
            check(Tiles.defaults(Tiles.CLASSIC, VehicleProfile.PETROL_DCT)[2] == Telemetry.BOOST
                    && Tiles.defaults(Tiles.CLASSIC, VehicleProfile.PETROL_DCT)[7] == Tiles.CLUTCH
                    && Tiles.defaults(Tiles.CLASSIC, VehicleProfile.PETROL_MT)[7] == Telemetry.ENGINE_LOAD, "PD tiles as before");

            // the AD: 6AT from the table, no boost value, load where boost was
            CarModel.use("ad_kr");
            Telemetry n = boosted();
            VehicleProfile p = n.profile();
            check(p.trans == VehicleProfile.Trans.AT && !p.turbo && p.topGear == 6 && p.fuel == VehicleProfile.Fuel.PETROL, "AD: petrol 6AT, no turbo");
            check(!n.sample(Telemetry.BOOST, 1003).valid && n.sample(0, 1003).valid, "AD: rpm read, no boost value ('—')");
            check(Tiles.defaults(Tiles.CLASSIC, p)[2] == Telemetry.ENGINE_LOAD && !Tiles.available(Telemetry.BOOST, p), "AD: engine load in the boost tile, boost not offered");
            check(Tiles.defaults(Tiles.CLASSIC, p)[7] == Telemetry.THROTTLE_POS && !Tiles.available(Tiles.CLUTCH, p), "AD: no DCT clutch tile on a 6AT");
            check(Float.isNaN(GearRpm.perKmh(p, null, 3)), "6AT: no DCT ratio table, learned only");
            check(Telemetry.gearText(4, 3, p).equals("4") && Telemetry.gearText(Float.NaN, 0, p).equals("P"), "6AT: lever and gear as an automatic");

            // 변속기 pick: beats the table and the detection, steps 기본 → DCT → 자동 → 무단 → 수동 → 기본
            Telemetry.transPick = VehicleProfile.Trans.IVT;
            check(n.profile().trans == VehicleProfile.Trans.IVT && n.profile().topGear == 8, "pick IVT");
            CarModel.use("pd_kr");
            Telemetry.transPick = VehicleProfile.Trans.MT;
            check(boosted().profile() == VehicleProfile.PETROL_MT, "PD picked 수동: the 6MT profile");
            Telemetry.transPick = null;
            VehicleProfile.Trans s = null; StringBuilder seq = new StringBuilder();
            for (int i = 0; i < 5; i++) { s = VehicleProfile.nextPick(s); seq.append(s == null ? "기본" : VehicleProfile.transName(s)).append(' '); }
            check(seq.toString().equals("DCT 자동 무단 수동 기본 "), "steps: " + seq);
            check(VehicleProfile.of(VehicleProfile.Fuel.PETROL, VehicleProfile.Trans.AT, false) == VehicleProfile.of(VehicleProfile.Fuel.PETROL, VehicleProfile.Trans.AT, false), "shared instances");
            VehicleProfile.setRedline(6000);
            check(p.redline == 6000, "the redline reaches the new profiles too");
            VehicleProfile.setRedline(0);
        } finally {
            CarModel.use("pd_kr"); Telemetry.transPick = null;
        }
        System.out.println("CarModelTest: " + checks + " checks passed");
    }
}
