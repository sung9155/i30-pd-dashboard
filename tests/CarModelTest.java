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
    static float v(Telemetry t, int s, long at) { Telemetry.Sample x = t.sample(s, at); return x.valid ? x.value : Float.NaN; }
    static void is(Telemetry t, int s, long at, float want, String m) { float x = v(t, s, at); check(Float.isNaN(want) ? Float.isNaN(x) : Math.abs(x - want) < .06f, CarModel.current().product + " " + m + ": " + x + ", not " + want); }
    /** owner 12-30: the i40, the Maxcruz and the LF and Ioniq hybrids. Frames made up from the stock parser's bits, not recorded. */
    static void others() {
        float no = Float.NaN; long at = 1000;
        for (String p : new String[] {"vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
            CarModel.use(p); CarModel m = CarModel.current(); boolean old = p.matches("vf.*|nc.*"), lf = p.startsWith("lf"), ae = p.startsWith("ae"); java.util.Set<Integer> to = new java.util.HashSet<Integer>();
            check(m.mode == CarModel.TRIAL && !m.logo.isEmpty() && !m.turbo() && !m.asks() && !m.roots() && !m.model3d() && !m.cruiseLane() && m.hybrid() == !old && m.ids() == old, p + ": 시험, no boost, requests, root or 3D");
            for (int f = 0; f < 256; f++) if (m.slot(f) >= 0) check(to.add(m.slot(f)), p + ": one slot for " + m.slot(f));
            Telemetry t = new Telemetry();
            if (old) {
                t.hscanPd(0xc7, CarModel.B1_CLU1, b(0x80, 0x2c, 0xff, 0, 0, 0x41, 0xe2, 0x01), at); is(t, 7, at, 150, "speed"); is(t, Telemetry.ODOMETER, at, 12345.7f, "odometer"); is(t, Telemetry.PARK_BRAKE, at, 1, "parking brake");
                t.hscanPd(0xc7, CarModel.B1_CLU3, b(0, 0, 0, 0x48, 0x03, 0, 0, 0), at); is(t, Telemetry.RANGE, at, 420, "range");
                t.hscanPd(0xc7, CarModel.B1_EMS1, b(0xff, 128, 0x70, 0x17, 9, 10, 0, 0x7f), at); is(t, 0, at, 1500, "rpm"); is(t, Telemetry.ENGINE_LOAD, at, 50, "load"); is(t, Telemetry.TORQUE, at, no, "torque"); is(t, Telemetry.POWER, at, no, "power");
                t.hscanPd(0xc7, 0x09, b(0xc0 | 25, 184, 0, 0x80, 2, 60, 128, 20), at); is(t, 2, at, 90, "coolant"); is(t, 9, at, 50, "pedal"); is(t, Telemetry.BRAKE_SWITCH, at, 1, "brake"); is(t, Telemetry.THROTTLE_POS, at, no, "throttle"); is(t, Telemetry.CLUTCH, at, no, "clutch");
                // 0x220 the stock parser's way: 1123 = 1.0 m/s2, 923 = -1.0, 123 = 12.3 bar, 5095 = 10 deg/s
                t.hscanPd(0xc7, CarModel.B1_ESP2, b(0x63, 4, 0x9b, 3, 123, 0, 0xe7, 0x13), at); is(t, 11, at, .102f, "lateral"); is(t, 12, at, -.102f, "longitudinal"); is(t, 10, at, 12.3f, "brake pressure"); is(t, Telemetry.YAW, at, 10, "yaw");
                t.hscanPd(0xc7, CarModel.B1_ESP2, b(0x63, 0x84, 0x9b, 0x83, 123, 0x80, 0xe7, 0x93), at); for (int s : new int[] {10, 11, 12, Telemetry.YAW}) is(t, s, at, no, "a fault bit, " + s);
                t.hscanPd(0xc7, CarModel.B1_GWAY2, b(0, 1, 0x24, 0), at); is(t, Telemetry.WIPER, at, 2, "wiper"); is(t, Telemetry.TURN_LEFT, at, 1, "left"); is(t, Telemetry.TURN_RIGHT, at, 0, "right"); is(t, Telemetry.TAIL_LAMP, at, 1, "lamps");
                t.hscanPd(0xc7, CarModel.B1_TCU2, b(0, 0xf4, 0, 0, 0, 0, 0, 0), at); is(t, 8, at, 4, "gear");
                t.hscanPd(0xc7, 0x14, b(0, 0, 0, 130, 0, 0, 0, 0), at);
            } else {
                t.hscanPd(0xc7, CarModel.HEV_RANGE, b(0, 0, 0, 0x00, 105, 0), at); is(t, Telemetry.RANGE, at, 420, "range");
                t.hscanPd(0xc7, CarModel.HEV_PEDAL, b(0, 100, 0, 0, 0, 60, 10, 128), at); is(t, 9, at, 50, "pedal: byte 7, not the demanded torque in 6"); is(t, 2, at, no, "no coolant in this one");
                t.hscanPd(0xc7, CarModel.HEV_COOLANT, b(0, 184, 0, 0, 0, 0, 0, 0), at); is(t, 2, at, 90, "coolant");
                if (lf) t.hscanPd(0xc7, CarModel.HEV_OUTSIDE, b(0, 0, 0, 0, 130, 0, 0, 0), at);
                // the motor alone at 60 km/h: the engine at 0 rpm is a value, and the cluster's speed stays
                int ems = lf ? CarModel.B1_EMS1 : CarModel.HEV_RPM; check(to.contains(ems) && to.contains(CarModel.GW_SPEED), p + ": rpm and speed");
                t.hscanPd(0xc7, ems, b(0, 0, 0, 0, 0, 0, 0, 0), at); t.hscanPd(0xc7, CarModel.GW_SPEED, b(120, 0, 0, 0, 0, 0), at);
                is(t, 0, at, 0, "rpm on the motor"); is(t, 7, at, 60, "speed on the motor"); is(t, Telemetry.ENGINE_LOAD, at, lf ? 0 : no, "load");
                check(to.contains(ae ? CarModel.HEV_GEAR : CarModel.HEV_LEVER) && !to.contains(ae ? CarModel.HEV_LEVER : CarModel.HEV_GEAR), p + ": the gear it is in is the Ioniq's alone");
                t.hscanPd(0xc7, ae ? CarModel.HEV_GEAR : CarModel.HEV_LEVER, b(0x34, 5, 0, 0, 60, 0, 0, 0), at); is(t, 8, at, ae ? 3 : no, "gear");
                check(t.profile().topGear == 6 && t.profile().trans == (ae ? VehicleProfile.Trans.DCT : VehicleProfile.Trans.AT) && t.profile().fuel == VehicleProfile.Fuel.PETROL && t.profile().label.equals(ae ? "PETROL 6DCT" : "PETROL 6AT"), p + ": " + t.profile().label);
            }
            is(t, Telemetry.AMBIENT, at, old || lf ? 25 : no, "outside");
            int lever = old ? CarModel.B1_TCU1 : ae ? CarModel.HEV_GEAR : CarModel.HEV_LEVER; int[][] sel = {{0, 0}, {7, 1}, {6, 2}, {5, 3}, {8, 4}};
            for (int[] s : sel) { t.hscanPd(0xc7, lever, b(1, s[0], 0, 0, 90, 0, 0, 0), at); is(t, Telemetry.GEAR_SELECTOR, at, s[1], "lever " + s[0]); }
            t.hscanPd(0xc7, lever, b(0, 0, 0, 0, 0, 0, 0, 0), at); is(t, Telemetry.GEAR_SELECTOR, at, no, "an empty frame is no P");
            t.hscanPd(0xc7, CarModel.ABS_LAMP, b(0xff, 0xff, 0xff, 0xff, 0, 0, 0, 0), at); is(t, Telemetry.ABS, at, no, "no data, no lamp");
            for (int s : new int[] {Telemetry.BOOST, Telemetry.TPMS_FL, Telemetry.FUEL_RATE, Telemetry.STEER_TORQUE}) is(t, s, at, no, "'—' " + s);
        }
    }
    public static void main(String[] a) throws Exception {
        try {
            // the table
            CarModel pd = CarModel.of("pd_kr"), ad = CarModel.of("ad_kr"), js = CarModel.of("js_kr"), none = CarModel.of(null);
            check(pd.mode == CarModel.FULL && pd.decodes() && pd.turbo() && pd.trans == null, "pd_kr: full, detected gearbox, turbo");
            check(ad.mode == CarModel.TRIAL && ad.decodes() && !ad.turbo() && ad.trans == VehicleProfile.Trans.AT, "ad_kr: 시험, 6AT, no turbo");
            check(js.mode == CarModel.TRIAL && js.decodes() && js.turbo() && js.trans == null, "js_kr: 시험, 1.6 T, detected gearbox");
            check(none.mode == CarModel.RECORD && !none.decodes(), "others: 기록만");
            check(CarModel.current() == pd, "host default: the PD");
            // the unit without Blue Link: six cars' micom has no table to hand on; every other car's unit, and theirs with Blue Link, is as before
            String none6 = " ig_kr ig19_kr ighev_kr os_kr os19_kr nc18_kr ";
            for (String p : "pd_kr ad_kr adpe_kr js_kr jsn_kr os_kr os19_kr lffl_kr lfflhev_kr lfflphev_kr ig_kr ighev_kr ig19_kr ighev19_kr tlfl_kr qx_kr tm_kr osev_kr aeev_kr aehev_kr aephev_kr vf_kr vfsd_kr nc18_kr".split(" ")) {
                check(CarModel.silent(p, "daudiopluslow_" + p) == none6.contains(" " + p + " "), p + ": the unit without Blue Link");
                check(!CarModel.silent(p, "daudioplus_" + p) && !CarModel.silent(p, null) && !CarModel.silent(p, ""), p + ": with Blue Link, or not known");
            }
            check("ad_kr trial".equals(ad.tag()) && "js_kr trial".equals(js.tag()), "log tags");
            check("i30 PD".equals(pd.logo) && "AD".equals(ad.logo) && "JS".equals(js.logo) && "".equals(CarModel.of("jsn_kr").logo), "logo: the code only, AD / JS (owner 12-22)");
            check("".equals(none.logo) && "".equals(CarModel.of("osev_kr").logo) && "코나 EV".equals(CarModel.of("osev_kr").name) && "zz_kr".equals(CarModel.of("zz_kr").name), "logo: any other car leaves it empty, 진단 shows an unknown product as it is");
            check("AD".equals(CarModel.of("adpe_kr").logo) && "아반떼 AD 후기형".equals(CarModel.of("adpe_kr").name) && "adpe_kr trial".equals(CarModel.of("adpe_kr").tag()), "AD PE: AD, 시험");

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
            for (String h : new String[] {"lfflhev_kr2", "lfflphev", "lf_kr"}) check(CarModel.of(h).mode == CarModel.RECORD, h + ": 기록만");
            int[][] at = {{0x02, 0x02}, {0x08, 0x08}, {0x0e, 0x10}, {0x10, 0x12}, {0x11, 0x13}, {0x12, 0x14}, {0x14, 0x17}, {0x16, 0x19}, {0x18, 0x1b}, {0x19, 0x1c}, {0x1a, 0x1d}, {0x1c, 0x1f}, {0x1d, 0x20}, {0x1e, 0x0e}, {0x20, 0x16}, {0x21, 0x21}, {0x26, -1}, {0x28, -1}, {0xff, -1}};
            for (int[] s : at) check(lf.slot(s[0]) == s[1], "LF slot " + Integer.toHexString(s[0]));
            boolean[] had = new boolean[256]; for (int f = 0; f < 256; f++) { int s = lf.slot(f); if (s >= 0) { check(!had[s], "one LF slot for " + s); had[s] = true; } }
            { Telemetry l = boosted(); check(!l.sample(Telemetry.BOOST, 1003).valid && Tiles.defaults(Tiles.CLASSIC, l.profile())[2] == Telemetry.ENGINE_LOAD, "LF: load, not boost"); check(l.profile().topGear == 6, "LF: 6AT");
              check(Telemetry.mtGear(3000, 60) == 0, "LF: no gear from the PD's 6MT ratios"); check(Float.isNaN(GearRpm.perKmh(VehicleProfile.PETROL_DCT, null, 3)), "LF: no PD ratio table"); }
            { Telemetry l = new Telemetry(); l.hscanPd(0xc7, 0x1f, b(0, 0, 0x80, 0, 0, 0, 0, 0), 1004); check(l.sample(8, 1004).valid && l.sample(8, 1004).value == 8, "LF: the 2.0T's 8th gear");
              CarModel.use("pd_kr"); l = new Telemetry(); l.hscanPd(0xc7, 0x1f, b(0, 0, 0x80, 0, 0, 0, 0, 0), 1004); check(!l.sample(8, 1004).valid, "PD: no 8th gear, as before"); }
            // the AD facelift (owner 12-25): Can2B20JFPEMessage's slots (the Veloster N's numbers); the IVT until the car is recognised
            CarModel pe = CarModel.of("adpe_kr"); CarModel.use("adpe_kr");
            check(pe.trans == VehicleProfile.Trans.IVT && !pe.turbo() && pe.battery() && !pe.model3d() && "ad".equals(CarModel.icon("adpe_kr")), "adpe_kr: IVT, no turbo, no 3D, the AD's icon");
            for (String h : new String[] {"adpe_kr2", "adpehev_kr", "adpe", "adpe_us"}) check(CarModel.of(h).mode == CarModel.RECORD && !CarModel.of(h).decodes(), h + ": 기록만");
            // {its slot, the PD's}: every slot the decoder reads (HscanFrameDecoder.expectedSize), and the PD's numbers that mean something else here
            int[][] peAt = {{0x07, 0x00}, {0x09, 0x01}, {0x10, 0x02}, {0x11, 0x03}, {0x12, 0x04}, {0x20, 0x08}, {0x73, 0x09}, {0x22, 0x0a}, {0x23, 0x0b}, {0x24, 0x0c}, {0x28, 0x0e}, {0x2b, 0x10}, {0x2e, 0x12},
                {0x30, 0x13}, {0x31, 0x14}, {0x44, 0x17}, {0x53, 0x19}, {0x5c, 0x1b}, {0x5d, 0x1c}, {0x5e, 0x1d}, {0x60, 0x1f}, {0x66, 0x20}, {0x76, 0x21}, {0x00, -1}, {0x01, -1}, {0x02, -1}, {0x08, -1}, {0x21, -1}, {0x27, -1}, {0x5a, -1}, {0x6e, -1}, {0xff, -1}};
            for (int[] s : peAt) check(pe.slot(s[0]) == s[1], "AD PE slot " + Integer.toHexString(s[0]));
            had = new boolean[256]; int peSlots = 0; for (int f = 0; f < 256; f++) { int s = pe.slot(f); if (s >= 0) { peSlots++; check(!had[s], "one AD PE slot for " + s); had[s] = true; } }
            check(peSlots == 36, "AD PE: 36 slots, " + peSlots);
            // an IVT: the lever, never a gear, a shift recommendation or a step scale, whatever the car sends
            { Telemetry v = new Telemetry(); long at0 = 1000; check(v.profile() == VehicleProfile.of(VehicleProfile.Fuel.PETROL, VehicleProfile.Trans.IVT, false) && v.profile().topGear == 0, "IVT until recognised"); check(new com.veloster.neondrive.PdSignals(v).transmission() == 1, "IVT: no H gate in 네온 드라이브");
              for (int g = 1; g <= 8; g++) { at0 += 100; v.hscanPd(0xc7, 0x1d, b(0, 5, 0x70, 0, 0, 0, 0, g), at0); v.hscanPd(0xc7, 0x1f, b(0, 0, g << 4, 0, 0, 0, 0, 0), at0); v.hscanPd(0xc7, 0x10, b(0, 0, 0, 0, 0, 70, g << 2 | 1, 0), at0);
                  check(!v.sample(8, at0).valid && !v.sample(Telemetry.SHIFT_HINT, at0).valid && v.sample(Telemetry.GEAR_SELECTOR, at0).value == 3, "IVT, step " + g + " sent: none shown"); }
              for (int s = 0; s < 5; s++) for (float g : s == 0 ? new float[] {Float.NaN} : new float[] {Float.NaN, 1, 3, 8}) check(Telemetry.gearText(g, s, v.profile()).matches("[PRNDM]"), "IVT: " + Telemetry.gearText(g, s, v.profile()));
              check(Float.isNaN(GearRpm.perKmh(v.profile(), null, 1)), "IVT: no rpm by gear");
              CarModel.use("lffl_kr"); v = new Telemetry(); v.hscanPd(0xc7, 0x10, b(0, 0, 0, 0, 0, 70, 3 << 2 | 1, 0), 1000); check(v.sample(Telemetry.SHIFT_HINT, 1000).valid, "another car: the recommendation as before"); }
            // the Grandeur IG before its facelift (owner 12-25): Can2AIGMessage's slots; the speed, odometer and range from the gateway's messages
            CarModel ig = CarModel.of("ig_kr"); CarModel.use("ig_kr");
            check("ig_kr trial".equals(ig.tag()) && ig.trans == VehicleProfile.Trans.AT && !ig.turbo() && "IG".equals(ig.logo) && "그랜저 IG".equals(ig.name) && ig.battery() && !ig.asks() && !ig.roots() && !ig.model3d() && "ig".equals(CarModel.icon("ig_kr")), "ig_kr: 시험, an automatic, no turbo, no requests, no 3D");
            for (String h : new String[] {"ighev_kr2", "ighev19", "ighev20_kr", "ig19_kr2", "ig_kr2", "ig", "IG_KR", "ig_us"}) check(CarModel.of(h).mode == CarModel.RECORD && CarModel.of(h).logo.isEmpty() && !CarModel.of(h).decodes(), h + ": 기록만");
            int[][] igAt = {{0x00, 0x00}, {0x01, -1}, {0x02, CarModel.GW_ODO}, {0x03, CarModel.GW_SPEED}, {0x04, -1}, {0x05, -1}, {0x06, CarModel.GW_RANGE}, {0x07, 0x01}, {0x09, 0x06}, {0x0a, 0x10}, {0x0b, 0x08}, {0x0c, 0x09}, {0x0d, 0x0a}, {0x0e, 0x0b},
                {0x0f, 0x0c}, {0x10, 0x0d}, {0x11, 0x0e}, {0x14, 0x12}, {0x15, 0x13}, {0x16, 0x14}, {0x18, 0x19}, {0x1a, 0x1b}, {0x1b, 0x1c}, {0x1c, 0x1d}, {0x1e, 0x1f}, {0x1f, 0x20}, {0x20, -1}, {0x21, 0x21}, {0x23, -1}, {0x25, -1}, {0x27, -1}, {0x40, -1}, {0xff, -1}};
            for (int[] s : igAt) check(ig.slot(s[0]) == s[1], "IG slot " + Integer.toHexString(s[0]));
            { java.util.Set<Integer> to = new java.util.HashSet<Integer>(); int n2 = 0; for (int f = 0; f < 256; f++) if (ig.slot(f) >= 0) { n2++; check(to.add(ig.slot(f)), "one IG slot for " + ig.slot(f)); }
              check(n2 == 33, "IG: 33 slots, " + n2); for (int no : new int[] {0x02, 0x03, 0x04, 0x17, 0x15, 0x16}) check(!to.contains(no), "not on the IG: " + no);
              for (int gw = CarModel.GW_ODO; gw <= CarModel.GW_RANGE; gw++) check(gw > 0xff, "no other car's frame can carry it"); }
            { Telemetry g = new Telemetry(); long at0 = 1000;
              g.hscanPd(0xc7, CarModel.GW_ODO, b(0x41, 0xe2, 0x01, 0, 0, 0, 0, 0), at0); check(Math.abs(g.sample(Telemetry.ODOMETER, at0).value - 12345.7f) < .01f, "IG odometer 12345.7 km");
              g.hscanPd(0xc7, CarModel.GW_SPEED, b(121, 0, 0, 0, 0, 0), at0); check(g.sample(7, at0).valid && g.sample(7, at0).value == 60.5f, "IG speed, 0.5 km/h steps");
              g.hscanPd(0xc7, CarModel.GW_SPEED, b(0x2c, 0xfd, 0xff, 0xff, 0xff, 0xff), at0); check(g.sample(7, at0).value == 150, "IG speed: bit 8, the unit bit and the rest left out");
              g.hscanPd(0xc7, CarModel.GW_SPEED, b(0xff, 1, 0, 0, 0, 0), at0); check(!g.sample(7, at0).valid, "511: no speed");
              g.hscanPd(0xc7, CarModel.GW_RANGE, b(0x93, 0xf6, 0, 0, 0, 0), at0); check(g.sample(Telemetry.RANGE, at0).value == 420, "IG range 420 km, the unit bits left out");
              g.hscanPd(0xc7, CarModel.GW_RANGE, b(0xff, 0xff, 0, 0, 0, 0), at0); check(!g.sample(Telemetry.RANGE, at0).valid, "1023: no range");
              g.hscanPd(0xc7, CarModel.GW_ODO, b(0, 0, 0, 0, 0, 0, 0, 0), at0); check(!g.sample(Telemetry.ODOMETER, at0).valid, "0: no odometer");
              g.hscanPd(0xc7, CarModel.GW_SPEED, b(100, 0, 0, 0, 0, 0), at0); check(g.sample(7, at0 + 2000).valid && !g.sample(7, at0 + 2600).valid, "no message for 2.5 s: '—', not the last speed");
              for (int no : new int[] {Telemetry.DRIVE_MODE, Telemetry.AVG_FUEL, Telemetry.STEER_TORQUE, Telemetry.BOOST}) check(!g.sample(no, at0).valid, "IG: '—' " + no); }
            // owner 12-28: the Kona has the IG's table, the Tucson TL facelift, the Venue and the Santa Fe TM the AD facelift's; the TM's SAS11 is a byte longer
            CarModel tm = CarModel.of("tm_kr"); String[][] later = {{"os_kr", "코나", "OS", "ig_kr", "DCT"}, {"os19_kr", "코나", "OS", "ig_kr", "DCT"}, {"tlfl_kr", "투싼 TL 후기형", "TL", "adpe_kr", "DCT"}, {"qx_kr", "베뉴", "QX", "adpe_kr", "IVT"}, {"tm_kr", "싼타페 TM", "TM", "adpe_kr", "AT"}};
            for (String[] l : later) { CarModel m = CarModel.of(l[0]), as = CarModel.of(l[3]); CarModel.use(l[0]);
                check((l[0] + " trial").equals(m.tag()) && l[1].equals(m.name) && l[2].equals(m.logo) && l[2].toLowerCase().equals(CarModel.icon(l[0])) && m.trans.name().equals(l[4]) && m == CarModel.current(), l[0] + ": 시험, name, logo, gearbox");
                check(!m.turbo() && m.battery() && !m.asks() && !m.roots() && !m.model3d() && !m.pdGears(m.trans) && !m.pdGears(VehicleProfile.Trans.MT), l[0] + ": no boost until recognised, no requests, no 3D");
                for (int f = 0; f < 256; f++) { check(m.slot(f) == as.slot(f), l[0] + " slot " + f); for (int n2 = 1; n2 < 9; n2++) check(m.size(f, n2) == (m == tm && f == 0x19 ? 6 : n2), l[0] + " length " + f); } }
            for (String h : new String[] {"osev_kr", "os_kr2", "os20_kr", "tl_kr", "tlfl", "tmhev_kr", "tm_us", "qx", "vf", "vfsd", "nc_kr", "aeev_kr", "aehev", "ae_kr", "ig19", "ig20_kr", "ighev19_us"}) check(CarModel.of(h).mode == CarModel.RECORD && CarModel.of(h).logo.isEmpty() && !CarModel.of(h).decodes(), h + ": 기록만");
            // the Grandeur IG facelift (owner 12-28): Can2B20DH19Message, by CAN id
            { CarModel fl = CarModel.of("ig19_kr"), as = CarModel.of("adpe_kr"); CarModel.use("ig19_kr"); java.util.Set<Integer> to = new java.util.HashSet<Integer>();
              check("ig19_kr trial".equals(fl.tag()) && "그랜저 IG 후기형".equals(fl.name) && "IG".equals(fl.logo) && "ig".equals(CarModel.icon("ig19_kr")) && fl.trans == VehicleProfile.Trans.AT && fl == CarModel.current() && !fl.turbo() && fl.battery() && !fl.asks() && !fl.roots() && !fl.model3d() && !fl.pdGears(VehicleProfile.Trans.MT), "ig19_kr: 시험, an automatic, no turbo, no requests, no 3D");
              for (int f = 0; f < 256; f++) { int w = f == 0x78 ? CarModel.GW_ODO : f == 0x79 ? CarModel.GW_SPEED : f == 0x7b ? CarModel.GW_RANGE : f == 0x7f ? 0x27 : f >= 0x10 && f <= 0x12 ? -1 : as.slot(f);
                check(fl.slot(f) == w, "IG facelift slot " + Integer.toHexString(f)); if (w >= 0) check(to.add(w), "one slot for " + w); for (int n2 = 1; n2 < 9; n2++) check(fl.size(f, n2) == n2, "IG facelift lengths are the PD's"); }
              check(as.slot(0x10) == 2 && as.slot(0x79) == 0x27, "the AD facelift's table is its own"); }
            others();
            for (CarModel m : new CarModel[] {pd, ad, js, lf, pe, ig, tm, CarModel.of("ig19_kr")}) for (int f = 0; f < 256; f++) check(m.sent(f, 6) == (m == lf && f == 0x20 ? 2 : m.size(f, 6)), m.product + ": the length the table check wants");
            // no request and no root command on any 시험 or 기록만 car but the AD's way back (원래대로), and every way out asks the table
            for (String h : new String[] {"ad_kr", "js_kr", "lffl_kr", "adpe_kr", "adpe_kr2", "jsn_kr", "ig_kr", "ighev_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "osev_kr", "", null}) check(!CarModel.of(h).asks() && CarModel.of(h).roots() == "ad_kr".equals(h), h + ": no requests, no root");
            // ECU 번호 alone is open on the 시험 cars (owner 12-29): no other request with it
            for (String h : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr"}) check(CarModel.of(h).ids() && CarModel.of(h).asks() == h.equals("pd_kr"), h + ": ECU 번호");
            for (String h : new String[] {"jsn_kr", "ighev_kr", "ighev19_kr", "osev_kr", "aehev_kr", "aephev_kr", "aeev_kr", "lfflhev_kr", "lfflphev_kr", "", null}) check(!CarModel.of(h).ids(), h + ": 기록만 or a hybrid, no ECU 번호");
            // the poller's gate is Build.PRODUCT itself unless a bench unit stands in for a car, which no head unit and no release can (UsbBundleTest, benchCar)
            check(CarModel.bench == null, "no bench unless asked"); for (String h : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "ighev_kr", "os_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "", null}) check(CarModel.product(h) == h, h + ": the head unit's own product");
            String[][] gate = {{"shared/src/com/veloster/vehicle/DtcReader.java", "if(!CarModel.current().asks())throw"}, {"shared/src/com/veloster/vehicle/DtcReader.java", "if(!CarModel.current().ids())throw"}, {"shared/src/com/veloster/vehicle/ObdLive.java", "!\"pd_kr\".equals(CarModel.product(android.os.Build.PRODUCT)))return;"},
                {"shared/src/com/veloster/vehicle/FontManager.java", "if(!CarModel.of(android.os.Build.PRODUCT).roots())throw"}, {"apps/dashboard/src/com/veloster/navipatch/NaviPatchService.java", "CarModel.of(android.os.Build.PRODUCT).asks()"},
                {"apps/hub/src/com/veloster/carplayhub/StatsRepair.java", "if(!\"pd_kr\".equals(car)&&!\"ad_kr\".equals(car))return;"}};
            for (String[] g : gate) check(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(g[0])), "UTF-8").contains(g[1]), "the gate in " + g[0]);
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

            CarModel.use("pd_kr");
            Telemetry.transPick = VehicleProfile.Trans.MT;   // the 변속기 setting from before 12-25 (the picker: CarSpecTest)
            check(boosted().profile() == VehicleProfile.PETROL_MT, "PD picked 수동: the 6MT profile");
            Telemetry.transPick = null;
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
