package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import com.veloster.vehicle.VehicleProfile.Fuel;
import com.veloster.vehicle.VehicleProfile.Trans;
import java.util.ArrayList;
import java.util.List;

/**
 * 구성 표 (owner 12-25): every engine x gearbox sold in Korea with this head unit's cars, one row each. Which row the car is:
 * CarSense (told from the signals, or picked in 설정 → 차 · 번호판). A number is here only when two sources agree
 * (docs/GEAR_RATIOS_ko.md); 0 / NaN = not known, shown as '—'. The car's figures are asked for through the static methods:
 * a value only while every row still possible has the same one. The i30 PD answers none: its screens keep their own numbers.
 */
public final class CarSpec {
    public final String product, id;
    final String engine, gearbox;   // Korean, each with an English text
    public final Fuel fuel;
    public final boolean lpg, turbo;
    /** Displacement as the engine ECU sends it (EMS12 ENG_VOL), 0.1 L. */
    public final int cc10;
    public final Trans trans;
    public final int gears;
    /** The row in GearRpm's tables, -1: its ratios are not confirmed. */
    final int box;
    private int redline, shift, massKg;
    private float tankL = Float.NaN, tyreR = Float.NaN, cda = Float.NaN;

    private CarSpec(String product, String id, String engine, Fuel fuel, boolean lpg, int cc10, boolean turbo, Trans trans, int gears, int box) {
        this.product = product; this.id = id; this.engine = engine; this.fuel = fuel; this.lpg = lpg; this.cc10 = cc10; this.turbo = turbo;
        this.trans = trans; this.gears = gears; this.box = box;
        gearbox = trans == Trans.DCT ? "7단 DCT" : trans == Trans.MT ? "6단 수동" : gears == 8 ? "8단 자동" : "6단 자동";
    }
    /** The row's own figures; 0 / NaN: not known. tyreR: rolling radius, m. cda: drag area, m2. */
    CarSpec fixed(int redline, int shift, float tankL, int massKg, float tyreR, float cda) {
        this.redline = redline; this.shift = shift; this.tankL = tankL; this.massKg = massKg; this.tyreR = tyreR; this.cda = cda; return this;
    }

    private static CarSpec petrol(String car, String id, String engine, int cc10, Trans t, int gears, int box) { return new CarSpec(car, id, engine, Fuel.PETROL, false, cc10, false, t, gears, box); }
    private static CarSpec turbo(String car, String id, String engine, int cc10, Trans t, int gears, int box) { return new CarSpec(car, id, engine, Fuel.PETROL, false, cc10, true, t, gears, box); }
    private static CarSpec lpi(String car, String id, String engine, int cc10, Trans t) { return new CarSpec(car, id, engine, Fuel.PETROL, true, cc10, false, t, 6, -1); }
    private static CarSpec diesel(String car, String id, String engine, int cc10, Trans t) { return new CarSpec(car, id, engine, Fuel.DIESEL, false, cc10, true, t, t == Trans.MT ? 6 : 7, -1); }

    /** Ids are saved and sent to the phone: never renamed. */
    private static final CarSpec[] ALL = {
        turbo("pd_kr", "14t_dct", "1.4 터보", 14, Trans.DCT, 7, -1),
        turbo("pd_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1),
        turbo("pd_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3),
        diesel("pd_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT),

        petrol("ad_kr", "16g_at", "1.6 가솔린", 16, Trans.AT, 6, GearRpm.A6GF1),
        petrol("ad_kr", "16g_mt", "1.6 가솔린", 16, Trans.MT, 6, -1),
        petrol("ad_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, GearRpm.A6GF1),
        turbo("ad_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1),
        turbo("ad_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3),
        diesel("ad_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT),
        diesel("ad_kr", "16d_mt", "1.6 디젤", 16, Trans.MT),
        lpi("ad_kr", "16l_at", "1.6 LPi", 16, Trans.AT),

        turbo("js_kr", "14t_dct", "1.4 터보", 14, Trans.DCT, 7, -1),
        turbo("js_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1),
        turbo("js_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3),

        petrol("lffl_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, -1),
        turbo("lffl_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7UF1),
        turbo("lffl_kr", "20t_at", "2.0 터보", 20, Trans.AT, 8, GearRpm.A8LF1),
        diesel("lffl_kr", "17d_dct", "1.7 디젤", 17, Trans.DCT),
        lpi("lffl_kr", "20l_at", "2.0 LPi", 20, Trans.AT),
        lpi("lffl_kr", "20l_mt", "2.0 LPi", 20, Trans.MT),
    };
    private static final CarSpec[] NONE = {};
    private static volatile String rowsOf = ""; private static volatile CarSpec[] rows = NONE;
    /** The car's rows, in the picker's order; none for a car that is not in the table. */
    public static CarSpec[] rows(String product) {
        CarSpec[] r = rows; if (product.equals(rowsOf) && (r.length == 0 || r[0].product.equals(product))) return r;
        List<CarSpec> l = new ArrayList<CarSpec>(); for (CarSpec s : ALL) if (s.product.equals(product)) l.add(s);
        r = l.toArray(NONE); rows = r; rowsOf = product; return r;
    }
    /** "1.6 터보 · 7단 DCT". */
    public String name() { return UiText.t(engine) + " · " + UiText.t(gearbox); }

    /** The one row this car is (settled or picked), null while several are possible. */
    public static CarSpec current() { return CarSense.row(); }

    private static final int TANK = 0, MASS = 1, REDLINE = 2, SHIFT = 3, TYRE = 4, CDA = 5;
    private float get(int k) {
        switch (k) { case TANK: return tankL; case MASS: return massKg; case REDLINE: return redline; case SHIFT: return shift; case TYRE: return tyreR; default: return cda; }
    }
    /** The value all possible rows share, NaN when they differ, one lacks it, or on the i30 PD. */
    private static float common(int k) {
        if (CarModel.current() == CarModel.PD) return Float.NaN;
        CarSpec[] r = rows(CarModel.current().product); int m = CarSense.mask(); float v = Float.NaN; boolean first = true;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { float x = r[i].get(k); if (Float.isNaN(x) || x == 0 || !first && x != v) return Float.NaN; v = x; first = false; }
        return v;
    }
    private static int whole(float v) { return Float.isNaN(v) ? 0 : Math.round(v); }
    /** Fuel tank, L; NaN not known. */
    public static float tankL() { return common(TANK); }
    /** Mass, kg; 0 not known. */
    public static int massKg() { return whole(common(MASS)); }
    public static int redline() { return whole(common(REDLINE)); }
    public static int shift() { return whole(common(SHIFT)); }
    /** The stock tyre's rolling radius, m; NaN not known. */
    public static float tyreR() { return common(TYRE); }
    public static float cda() { return common(CDA); }
}
