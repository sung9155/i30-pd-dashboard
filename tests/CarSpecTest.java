package com.veloster.vehicle;

import com.veloster.vehicle.VehicleProfile.Fuel;
import com.veloster.vehicle.VehicleProfile.Trans;

/** 차 구성 자동 인식 (owner 12-25): each car of CarSpec told from made-up frames, kept for the next start, never flipping; the pick and
 *  the 변속기 setting from before it; the i30 PD's profile as it was. Synthetic frames only. */
public final class CarSpecTest {
    static int checks;
    static void check(boolean ok, String m) { checks++; if (!ok) throw new AssertionError(m); }
    static byte[] b(int... v) { byte[] r = new byte[v.length]; for (int i = 0; i < v.length; i++) r[i] = (byte) v[i]; return r; }

    /** A made-up car: what its ECUs send, 20 times a second. */
    static final class Car {
        final int vol, tcu, gear; final boolean diesel, lever, boost, pull; int n; final Telemetry t = new Telemetry(); GearRatios learned;
        Car(int vol, boolean diesel, boolean lever, int tcu, int gear, boolean boost, boolean pull) { this.vol = vol; this.diesel = diesel; this.lever = lever; this.tcu = tcu; this.gear = gear; this.boost = boost; this.pull = pull; }
        void run(long from, long ms) {
            for (long now = from; now < from + ms; now += 50, n++) {
                int rpm = 3000 * 4, load = pull ? 230 : 50;
                t.hscanPd(0xc7, 0x08, b(5, 11, rpm & 255, rpm >> 8, load, 10, 0, 0x7f), now);
                t.hscanPd(0xc7, 0x09, b((n % 4 << 6) | (n % 4 == 1 ? tcu : n % 4 == 3 ? 20 : 0), 0xaf, 0, 0x0c, 0, 0, 0, vol), now);
                t.hscanPd(0xc7, 0x0c, b(0, 0, 0, 0, 0, 0, diesel ? 0 : 0x5e, 0), now);
                t.hscanPd(0xc7, 0x0a, b(0xd8, 0x80, 0, 0x8e, 0, 0, 0, 0), now);
                int raw = boost ? 1200 : 760;
                t.hscanPd(0xc7, 0x0e, b(0x1d, 0x1d, (raw & 15) << 4, raw >> 4, 0, 0, 0x80, 0), now);
                t.hscanPd(0xc7, 0x1d, b(0, lever ? 5 : 0, 0x70, 0, 0, 0, 0, lever ? n & 255 : 0), now);
                if (lever) t.hscanPd(0xc7, 0x1f, b(0, 0, gear << 4, 0, 0, 0, 0, 0), now);
                CarSense.tick(t.hints(), learned, now);
            }
        }
    }
    static void fresh(String product) { CarModel.use(product); CarSense.reset(); CarSense.load("", null, null); }
    static String ids() { String s = CarSense.text(); return s.substring(s.indexOf(':') + 1); }
    /** A new car driven for 20 s. */
    static Car drive(String product, Car c, String want) {
        fresh(product); c.run(1000, 20000); check(ids().equals(want), product + ": " + ids() + ", want " + want); return c;
    }
    static Car petrol(int vol, boolean lever, int tcu, int gear, boolean boost, boolean pull) { return new Car(vol, false, lever, tcu, gear, boost, pull); }
    static Car diesel(int vol, boolean lever, int tcu) { return new Car(vol, true, lever, tcu, 3, false, false); }

    public static void main(String[] a) {
        try {
            // the table: ids once per car, no box of another gearbox, the cars as sold in Korea
            int[] want = {4, 8, 3, 6, 6, 5, 2, 2, 3, 2, 3, 3, 2, 2, 2, 1, 1, 1, 1, 1, 1}; String[] cars = {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"};
            for (int i = 0; i < cars.length; i++) { CarSpec[] r = CarSpec.rows(cars[i]); check(r.length == want[i], cars[i] + " rows " + r.length);
                java.util.Set<String> ids = new java.util.HashSet<String>(); for (CarSpec s : r) { check(s.product.equals(cars[i]) && ids.add(s.id), s.id); check((s.trans == Trans.IVT) == s.id.equals("16g_ivt") && s.gears == (s.trans == Trans.DCT ? s.product.startsWith("ae") ? 6 : 7 : s.id.equals("20t_at") || s.trans == Trans.IVT || s.id.matches("25g_at|30g_at|33g_at|22d_at|20d_at") && !(s.product + s.id).equals("nc18_kr33g_at") ? 8 : 6), s.id + " gears"); } }
            check(CarSpec.rows("adpe_kr2").length == 0 && CarSpec.rows("adpehev_kr").length == 0 && CarSpec.rows("ighev_kr2").length == 0 && CarSpec.rows("osev_kr").length == 0 && CarSpec.rows("jsn_kr").length == 0 && CarSpec.rows("osev_kr").length == 0 && CarSpec.rows("ighev20_kr").length == 0, "not opened: no rows");

            // ECU 번호: a transmission is asked only when there surely is one, whatever else is not told yet
            fresh("ad_kr"); check(CarSense.tcu() == -1, "AD, nothing seen: it may be a manual"); drive("ad_kr", petrol(16, true, 10, 3, false, false), "16g_at,16l_at"); check(CarSense.tcu() == 1, "AD automatic");
            drive("ad_kr", petrol(16, false, 0, 0, false, false), "16g_mt,16t_mt"); check(CarSense.tcu() == 0, "AD manual, engine not told"); CarSense.pick(CarSpec.rows("ad_kr")[0]); check(CarSense.tcu() == 1, "picked: the automatic");
            for (String h : new String[] {"js_kr", "lffl_kr", "adpe_kr", "qx_kr"}) { fresh(h); check(CarSense.tcu() == -1, h + ": sold with a manual too"); }
            for (String h : new String[] {"ig_kr", "ig19_kr", "os_kr", "os19_kr", "tlfl_kr", "tm_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) { fresh(h); check(CarSense.tcu() == 1, h + ": never a manual"); }
            CarModel.use("jsn_kr"); check(CarSense.tcu() == -1, "no rows: not known");

            // i40 and the Maxcruz: no petrol timing in their messages, so EMS2's ENG_VOL and CONF_TCU alone
            Object[][] told = {{"vf_kr", 20, 0, "20g_at", VehicleProfile.Fuel.PETROL, 6}, {"vfsd_kr", 17, 11, "17d_dct", VehicleProfile.Fuel.DIESEL, 7}, {"nc18_kr", 22, 0, "22d_at", VehicleProfile.Fuel.DIESEL, 8}, {"nc18_kr", 33, 0, "33g_at", VehicleProfile.Fuel.PETROL, 6}};
            for (Object[] o : told) { CarModel.use((String) o[0]); CarSense.reset(); CarSense.load("", null, null); Telemetry t = new Telemetry(); int box = (Integer) o[2];
                for (int i = 0; i < 400; i++) { long at = 1000 + i * 50; t.hscanPd(0xc7, 0x09, new byte[] {(byte) (i % 2 == 0 ? 0x40 | box : 0xc0 | 30), (byte) 184, 0, 0, 1, 30, 20, (byte) (int) (Integer) o[1]}, at); t.hscanPd(0xc7, CarModel.B1_EMS1, new byte[] {0, 30, 0x40, 0x1f, 0, 0, 0, 0}, at); t.hscanPd(0xc7, CarModel.B1_TCU1, new byte[] {1, 5, 0, 0, (byte) i, 0, 0, 0}, at); CarSense.tick(t.hints(), null, at); }
                check(ids().equals(o[3]) && t.profile().fuel == o[4] && t.profile().topGear == (Integer) o[5], o[0] + " " + o[1] + ": " + ids() + " " + t.profile().label); }

            // 벨로스터 JS
            Car c = drive("js_kr", petrol(16, true, 11, 3, true, false), "16t_dct");
            check(c.t.profile() == VehicleProfile.PETROL_DCT && CarSpec.current().box == GearRpm.D7GF1, "JS 1.6T DCT: profile");
            drive("js_kr", petrol(14, true, 11, 3, true, false), "14t_dct"); drive("js_kr", petrol(13, true, 11, 3, true, false), "14t_dct");   // 1353 cc, sent either way
            c = drive("js_kr", petrol(16, false, 0, 0, true, false), "16t_mt"); check(c.t.profile() == VehicleProfile.PETROL_MT, "JS manual");
            fresh("js_kr"); check(CarModel.current().turbo() && ids().equals("14t_dct,16t_dct,16t_mt"), "JS, nothing seen: every row is a turbo, boost shown at once");

            // 아반떼 AD
            fresh("ad_kr"); Telemetry none = new Telemetry(); VehicleProfile p = none.profile();
            check(!CarModel.current().turbo() && p.trans == Trans.AT && p.topGear == 6 && !p.turbo, "AD, nothing seen: 6AT, boost '—'");
            check(CarSense.name().equals("Checking") || CarSense.name().equals("확인 중"), "nothing in common yet: " + CarSense.name());
            drive("ad_kr", petrol(20, true, 0, 3, false, false), "20g_at");
            c = drive("ad_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); check(c.t.profile() == VehicleProfile.PETROL_DCT && CarModel.current().turbo(), "AD Sport DCT: boost comes on");
            c.run(21000, 200); check(c.t.sample(Telemetry.BOOST, 21200).valid, "... and is read");
            c = drive("ad_kr", petrol(16, true, 10, 3, false, false), "16g_at,16l_at");   // never told apart: petrol and LPi
            check(c.t.profile() == VehicleProfile.of(Fuel.PETROL, Trans.AT, false) && CarSpec.current() == null && CarSense.box() == -1, "AD 1.6 GDi / LPi: the same screen");
            c = drive("ad_kr", petrol(16, false, 0, 0, true, false), "16t_mt"); check(CarModel.current().pdGears(Trans.MT), "AD Sport 6MT");
            check(Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 4, "AD Sport 6MT: the gear from the M6CF3's ratios");
            drive("ad_kr", petrol(16, false, 0, 0, false, false), "16g_mt,16t_mt"); check(Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 0, "GDi or turbo manual not told yet: no gear");
            drive("ad_kr", petrol(16, false, 0, 0, false, true), "16g_mt");   // full load, no pressure
            check(Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 0, "AD 1.6 GDi 6MT: its ratios are not confirmed, no gear");
            c = drive("ad_kr", diesel(16, true, 11), "16d_dct"); check(c.t.profile() == VehicleProfile.of(Fuel.DIESEL, Trans.DCT, false), "AD diesel DCT");
            check(!c.t.sample(Telemetry.BOOST, 20999).valid && !c.t.sample(Telemetry.DPF_SOOT, 20999).valid, "AD diesel: the i30 diesel's boost and soot formulas are not used");
            drive("ad_kr", diesel(16, false, 0), "16d_mt");

            // LF 쏘나타 (its slots come with CarModel.LF; the rows and the telling are here)
            {
                drive("lffl_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); drive("lffl_kr", diesel(17, true, 11), "17d_dct");
                drive("lffl_kr", diesel(16, true, 11), "17d_dct");   // 1685 cc sent cut off: the fuel comes first
                c = drive("lffl_kr", petrol(20, true, 0, 8, false, false), "20t_at"); check(c.t.profile().topGear == 8 && c.t.sample(8, 20999).value == 8, "LF 2.0T: 8th gear shown");
                drive("lffl_kr", petrol(20, true, 0, 3, true, false), "20t_at"); drive("lffl_kr", petrol(20, true, 0, 3, false, true), "20g_at,20l_at"); drive("lffl_kr", petrol(20, false, 0, 0, false, false), "20l_mt");
                c = petrol(20, true, 0, 3, false, false); c.learned = GearTable.drive(new float[]{4.4f, 2.726f, 1.834f, 1.392f, 1, .774f}, 27, 2, 4, 5, 6); drive("lffl_kr", c, "20g_at,20l_at");   // driven gears that no 8AT has
            }

            // 아반떼 AD 후기형 (owner 12-25): the IVT told by CONF_TCU 10 (CanCsm.getGearType's CVT), the LPi's 6AT by 0
            {
                fresh("adpe_kr"); check(ids().equals("16g_ivt,16g_mt,16t_dct,16t_mt,16d_dct,16l_at") && new Telemetry().profile().trans == Trans.IVT && !CarModel.current().turbo(), "AD PE, nothing seen: IVT, boost '—'");
                c = drive("adpe_kr", petrol(16, true, 10, 3, false, false), "16g_ivt"); check(CarSense.name().equals("1.6 가솔린 · 무단") || CarSense.name().equals("1.6 petrol · CVT"), "IVT: " + CarSense.name());
                check(!c.t.sample(8, 20999).valid && c.t.sample(Telemetry.GEAR_SELECTOR, 20999).value == 3 && c.t.sample(0, 20999).value == 3000, "IVT: the lever and the rpm, no gear"); check(CarSpec.tankL() == 47 && CarSpec.massKg() == 1250, "IVT: tank, weight");
                drive("adpe_kr", petrol(16, true, 10, 8, false, false), "16g_ivt"); drive("adpe_kr", petrol(16, true, 10, 3, false, true), "16g_ivt");
                c = drive("adpe_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); check(c.t.profile() == VehicleProfile.PETROL_DCT && c.t.sample(8, 20999).value == 3 && CarModel.current().turbo(), "AD PE Sport DCT: gears and boost come on");
                c = drive("adpe_kr", petrol(16, false, 0, 0, true, false), "16t_mt"); check(CarModel.current().pdGears(Trans.MT) && Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 4, "AD PE Sport 6MT");
                drive("adpe_kr", petrol(16, false, 15, 0, false, true), "16g_mt"); check(Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 0, "AD PE 1.6 6MT: its ratios are not confirmed, no gear");
                c = drive("adpe_kr", diesel(16, true, 11), "16d_dct"); check(!c.t.sample(Telemetry.BOOST, 20999).valid && !c.t.sample(Telemetry.DPF_SOOT, 20999).valid && c.t.sample(8, 20999).value == 3, "AD PE diesel: gears, none of the i30 diesel's formulas");
                c = drive("adpe_kr", petrol(16, true, 0, 3, false, true), "16l_at"); check(c.t.profile().trans == Trans.AT && c.t.sample(8, 20999).value == 3, "AD PE LPi: the 6AT's gears");
                drive("ad_kr", petrol(16, true, 0, 3, false, false), "16g_at,16t_dct,16l_at"); drive("ad_kr", petrol(16, true, 15, 3, false, false), "16g_at,16l_at");   // the others: 0, 10, 15 as before
            }

            // 그랜저 IG (owner 12-25): told by the displacement; the 8AT from the engine or a 7th / 8th gear
            {
                fresh("ig_kr"); VehicleProfile p6 = new Telemetry().profile(); check(ids().equals("24g_at,30g_at,33g_at,22d_at,30l_at") && p6 == VehicleProfile.of(Fuel.PETROL, Trans.AT, false) && !CarModel.current().turbo(), "IG, nothing seen: an automatic, boost '—'");
                for (int v : new int[]{23, 24}) { c = drive("ig_kr", petrol(v, true, 0, 6, false, false), "24g_at"); check(c.t.profile().topGear == 6 && c.t.sample(8, 20999).value == 6, "IG 2.4: 6AT"); }
                c = drive("ig_kr", petrol(33, true, 0, 8, false, false), "33g_at"); p = c.t.profile();
                check(p.topGear == 8 && !p.turbo && p.label.equals("PETROL 8AT") && p != p6 && c.t.sample(8, 20999).value == 8, "IG 3.3: 8AT, no turbo");
                check(Telemetry.gearText(8, 3, p).equals("8") && Telemetry.gearText(8, 4, p).equals("M8") && Telemetry.gearText(8, 0, p).equals("8") && Telemetry.gearLabel(8).equals("8"), "8th shown");
                check(CarSense.name().equals("3.3 petrol · 8AT") || CarSense.name().equals("3.3 가솔린 · 8단 자동"), CarSense.name());
                for (int v : new int[]{29, 30}) { drive("ig_kr", petrol(v, true, 0, 5, false, false), "30g_at,30l_at"); drive("ig_kr", petrol(v, true, 0, 5, false, true), "30g_at,30l_at"); c = drive("ig_kr", petrol(v, true, 0, 7, false, false), "30g_at"); check(c.t.profile().topGear == 8, "IG 3.0 GDi: told from the LPi's 6AT by its 7th"); }
                for (int v : new int[]{21, 22}) { c = drive("ig_kr", diesel(v, true, 0), "22d_at"); p = c.t.profile(); check(p.fuel == Fuel.DIESEL && p.topGear == 8 && !p.turbo && !c.t.sample(Telemetry.BOOST, 20999).valid && !c.t.sample(Telemetry.DPF_SOOT, 20999).valid, "IG 2.2 diesel: 8AT, none of the i30 diesel's formulas"); }
                check(Float.isNaN(CarSpec.tankL()) && CarSpec.massKg() == 0 && CarSpec.redline() == 0 && Float.isNaN(CarSpec.tyreR()) && Float.isNaN(CarSpec.cda()) && CarSense.box() == -1, "IG: no figure one source has");
                VehicleProfile.setRedline(0); check(p.unknown(p.redline) && Float.isNaN(GearRpm.perKmh(p, null, 8)), "IG: no redline, no table's gear rpm");
                for (CarSpec s : CarSpec.rows("ig_kr")) { CarSense.pick(s); check(CarSpec.current() == s && new Telemetry().profile().topGear == s.gears && new Telemetry().profile().fuel == s.fuel, "IG picked " + s.id); } CarSense.pick(null);
                drive("lffl_kr", petrol(19, true, 0, 3, false, false), "20g_at,16t_dct,20t_at,20l_at");   // another car: 19 is no displacement of its, not believed (as before)
            }

            // 코나 (two products), 투싼 TL 후기형, 베뉴, 싼타페 TM (owner 12-28)
            for (String os : new String[]{"os_kr", "os19_kr"}) {
                fresh(os); check(ids().equals("16t_dct,16d_dct") && new Telemetry().profile().trans == Trans.DCT && !CarModel.current().turbo() && Float.isNaN(CarSpec.tankL()), os + ", nothing seen: the 7DCT, boost and tank '—'");
                c = drive(os, petrol(16, true, 11, 3, true, false), "16t_dct"); c.run(21000, 200); check(c.t.profile() == VehicleProfile.PETROL_DCT && c.t.sample(Telemetry.BOOST, 21200).valid && CarSpec.current().box == GearRpm.D7GF1 && CarSpec.tankL() == 50 && CarSpec.massKg() == 0 && CarSpec.redline() == 0, os + " 1.6T: boost, the i30's 7DCT, 50 L, no weight or redline");
                c = drive(os, diesel(16, true, 11), "16d_dct"); check(!c.t.sample(Telemetry.BOOST, 20999).valid && !c.t.sample(Telemetry.DPF_SOOT, 20999).valid && c.t.sample(8, 20999).value == 3 && Float.isNaN(CarSpec.tankL()), os + " diesel: gears, none of the i30 diesel's formulas");
            }
            {
                fresh("tlfl_kr"); check(ids().equals("20d_at,16d_dct,16t_dct") && new Telemetry().profile().trans == Trans.DCT && !CarModel.current().turbo(), "Tucson, nothing seen: the 7DCT, boost '—'");
                c = drive("tlfl_kr", diesel(20, true, 0), "20d_at"); check(c.t.profile().trans == Trans.AT && c.t.profile().topGear == 8 && Float.isNaN(CarSpec.tankL()), "Tucson 2.0 diesel: 8AT");
                c = drive("tlfl_kr", diesel(16, true, 11), "16d_dct"); check(c.t.profile().topGear == 7 && CarSpec.tankL() == 62, "Tucson 1.6 diesel: 7DCT");
                c = drive("tlfl_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); check(CarModel.current().turbo() && CarSense.box() == -1 && CarSpec.tankL() == 62, "Tucson 1.6T: boost, no ratios");
                fresh("qx_kr"); p = new Telemetry().profile(); check(ids().equals("16g_ivt,16g_mt") && p.trans == Trans.IVT && CarSpec.tankL() == 45 && !CarModel.current().turbo(), "Venue, nothing seen: the IVT, 45 L");
                c = drive("qx_kr", petrol(16, true, 10, 3, false, false), "16g_ivt"); check(!c.t.sample(8, 20999).valid && c.t.sample(Telemetry.GEAR_SELECTOR, 20999).value == 3, "Venue IVT: the lever, no gear");
                drive("qx_kr", petrol(16, false, 0, 0, false, false), "16g_mt"); check(Telemetry.mtGear(8.1f * 4.467f * .976f * 80, 80) == 0, "Venue 6MT: no gear from the i30's ratios");
                fresh("tm_kr"); p = new Telemetry().profile(); check(ids().equals("20d_at,22d_at,20t_at") && p.trans == Trans.AT && p.topGear == 8 && !CarModel.current().turbo(), "Santa Fe, nothing seen: the 8AT, boost '—'");
                drive("tm_kr", diesel(20, true, 0), "20d_at"); for (int v : new int[]{21, 22}) { c = drive("tm_kr", diesel(v, true, 0), "22d_at"); check(c.t.profile().topGear == 8 && CarSpec.tankL() == 71, "Santa Fe 2.2 diesel"); }
                c = drive("tm_kr", petrol(20, true, 0, 8, true, false), "20t_at"); check(c.t.sample(8, 20999).value == 8 && CarModel.current().turbo(), "Santa Fe 2.0T: 8th gear, boost");
            }

            // 그랜저 IG 후기형 (owner 12-28): three displacements, told apart at once
            {
                fresh("ig19_kr"); p = new Telemetry().profile(); check(ids().equals("25g_at,33g_at,30l_at") && p.trans == Trans.AT && !p.turbo && !CarModel.current().turbo() && Float.isNaN(CarSpec.tankL()), "IG facelift, nothing seen: an automatic, boost and tank '—'");
                for (int v : new int[]{24, 25}) { c = drive("ig19_kr", petrol(v, true, 0, 8, false, false), "25g_at"); check(c.t.sample(8, 20999).value == 8 && c.t.profile().topGear == 8 && CarSpec.tankL() == 70 && CarSpec.massKg() == 1575 && CarSpec.redline() == 0 && CarSense.box() == -1, "IG facelift 2.5: 8th gear, 70 L, no redline or ratios"); }
                c = drive("ig19_kr", petrol(33, true, 0, 5, false, false), "33g_at"); check(CarSpec.tankL() == 70 && CarSpec.massKg() == 1660, "IG facelift 3.3");
                for (int v : new int[]{29, 30}) { c = drive("ig19_kr", petrol(v, true, 0, 5, false, false), "30l_at"); check(c.t.profile().topGear == 6 && CarSpec.current().lpg && CarSpec.tankL() == 64 && CarSpec.massKg() == 1640, "IG facelift 3.0 LPi: the 6AT, 64 L"); }
            }

            // ratios learned wrong fit no table: that alone never names the row whose table is not known (AD was shown as LPi)
            c = petrol(16, true, 0, 3, false, false); c.learned = new GearRatios(); c.learned.restore("PETROL_DCT:133.0,80.0,56.0,43.0,0.0,0.0,0.0,0.0", "PETROL_DCT"); fresh("ad_kr"); c.run(1000, 20000);
            check(CarSpec.current() == null && ids().contains("16g_at"), "wrong ratios: " + ids());

            // kept: known at once at the next start; nothing flips for less than 30 s of the contrary, then the new result is taken
            drive("js_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); check(CarSense.dirty(), "to save"); String seen = CarSense.seen(); check(seen.equals("js_kr:16t_dct") && !CarSense.dirty(), "saved " + seen);
            CarSense.reset(); CarSense.load("", seen, null); check(ids().equals("16t_dct") && !CarSense.dirty(), "the next start: at once");
            c = petrol(14, true, 11, 3, true, false); c.run(1000, 25000); check(ids().equals("16t_dct"), "against it for 25 s: held"); c.run(26000, 10000); check(ids().equals("14t_dct") && CarSense.dirty(), "for 30 s: judged again");
            fresh("js_kr"); c = petrol(16, true, 11, 3, true, false); c.run(1000, 2500); check(ids().equals("14t_dct,16t_dct,16t_mt"), "under 3 s: not yet");
            CarSense.load("", "ad_kr:16g_at", null); check(ids().equals("14t_dct,16t_dct,16t_mt"), "another car's result (a moved settings backup) is not used");
            drive("js_kr", petrol(20, true, 0, 3, true, false), "14t_dct,16t_dct");   // a displacement no JS has is not believed

            // the pick beats what the car sends; 자동 goes back to it
            c = drive("js_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); CarSense.pick(CarSpec.rows("js_kr")[2]); c.run(21000, 40000);
            check(CarSense.picked() && ids().equals("16t_mt") && c.t.profile() == VehicleProfile.PETROL_MT, "picked"); CarSense.pick(null); check(ids().equals("16t_dct"), "자동 again");
            CarSense.load("16t_mt", "js_kr:16t_dct", null); check(ids().equals("16t_mt"), "the pick is kept"); CarSense.load("gone", "js_kr:16t_dct", null); check(ids().equals("16t_dct"), "an id this app does not know: 자동");

            // the 변속기 setting from before: one row with it = that row, several = only those, none = 자동
            fresh("js_kr"); CarSense.load("", null, Trans.MT); check(CarSense.picked() && ids().equals("16t_mt"), "JS 수동 carried over");
            CarSense.load("", null, Trans.DCT); check(!CarSense.picked() && ids().equals("14t_dct,16t_dct"), "JS DCT: two engines left");
            fresh("ad_kr"); CarSense.load("", null, Trans.DCT); check(ids().equals("16t_dct,16d_dct") && none.profile().trans == Trans.DCT, "AD DCT");
            CarSense.load("", null, Trans.IVT); check(!CarSense.picked() && CarSense.text().length() > 40, "무단 was never sold here: 자동"); CarSense.load("16g_mt", null, Trans.DCT); check(ids().equals("16g_mt"), "a new pick beats it");

            // i30 PD: named, but its profile stays Telemetry's own detection
            for (boolean lever : new boolean[]{true, false}) for (int vol : new int[]{14, 16}) for (boolean d : new boolean[]{false, true}) {
                fresh("pd_kr"); c = new Car(vol, d, lever, 11, 3, false, false); c.run(1000, 20000);
                check(c.t.profile() == VehicleProfile.of(d ? Fuel.DIESEL : Fuel.PETROL, lever ? Trans.DCT : Trans.MT), "PD profile as ever " + lever + vol + d); }
            drive("pd_kr", petrol(14, true, 11, 3, false, false), "14t_dct"); check(CarModel.current().pdGears(Trans.DCT) && GearRpm.perKmh(VehicleProfile.PETROL_DCT, null, 7) == 8.1f * 2.591f, "PD: gears as before");
            check(CarSpec.massKg() == 0 && Float.isNaN(CarSpec.tankL()) && CarSpec.redline() == 0, "PD: the table answers none");
            CarSense.load("", null, Trans.MT); check(new Telemetry().profile() == VehicleProfile.PETROL_MT, "PD 수동 as before"); CarSense.load("", null, Trans.DCT); check(new Telemetry().profile() == VehicleProfile.PETROL_DCT, "PD DCT as before");
            CarSense.pick(CarSpec.rows("pd_kr")[3]); check(new Telemetry().profile() == VehicleProfile.DIESEL_DCT, "PD diesel picked");

            // the phone: the car's result as sent, none of its own; an older car app sends none
            drive("ad_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); CarOutlet.config(new java.util.HashMap<String, Object>(), "ko"); String sent = (String) CarOutlet.cfg.get(CarSense.SENT);
            CarSense.reset(); CarSense.remote(sent); check(CarSpec.current() != null && CarSpec.current().id.equals("16t_dct") && CarModel.current().turbo(), "phone: " + sent); CarSense.remote(null); check(CarSpec.current() == null, "phone, an older car app");

            // the report's line
            c = drive("js_kr", petrol(16, true, 11, 3, true, false), "16t_dct"); check(CarSense.line(c.t).equals("js_kr 16t_dct auto (vol 16 chr 0 tcu 11/7 std 200)"), CarSense.line(c.t));
        } finally { CarModel.use("pd_kr"); CarSense.reset(); CarSense.load("", null, null); }
        System.out.println("PASS CarSpecTest (" + checks + " checks)");
    }
    /** Gears driven at k over the box's ratios. */
    static final class GearTable { static GearRatios drive(float[] box, float k, int... gears) { GearRatios l = new GearRatios(); long now = 0;
        for (int g : gears) for (int i = 0; i <= 30; i++) l.update(now += 100, g, 40 * k * box[g - 1], 40, false); return l; } }
}
