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
        gearbox = trans == Trans.IVT ? "무단" : trans == Trans.DCT ? gears == 6 ? "6단 DCT" : "7단 DCT" : trans == Trans.MT ? "6단 수동" : gears == 8 ? "8단 자동" : "6단 자동";
    }
    /** The row's own figures; 0 / NaN: not known. tyreR: rolling radius, m. cda: drag area, m2. */
    CarSpec fixed(int redline, int shift, float tankL, int massKg, float tyreR, float cda) {
        this.redline = redline; this.shift = shift; this.tankL = tankL; this.massKg = massKg; this.tyreR = tyreR; this.cda = cda; return this;
    }

    private static CarSpec petrol(String car, String id, String engine, int cc10, Trans t, int gears, int box) { return new CarSpec(car, id, engine, Fuel.PETROL, false, cc10, false, t, gears, box); }
    private static CarSpec turbo(String car, String id, String engine, int cc10, Trans t, int gears, int box) { return new CarSpec(car, id, engine, Fuel.PETROL, false, cc10, true, t, gears, box); }
    private static CarSpec lpi(String car, String id, String engine, int cc10, Trans t) { return new CarSpec(car, id, engine, Fuel.PETROL, true, cc10, false, t, 6, -1); }
    private static CarSpec diesel(String car, String id, String engine, int cc10, Trans t) { return new CarSpec(car, id, engine, Fuel.DIESEL, false, cc10, true, t, t == Trans.MT ? 6 : t == Trans.AT ? 8 : 7, -1); }

    // Rolling radius as the cluster's speed has it: the i30 PD's 225/40 R18 turns 2.058 m a round by its own hscan speed (GearRpm.K);
    // the others by their size against it. A car's stock sizes are within 2 % of each other.
    private static final float R_40R18 = .3275f, R_AD = .326f, R_LF = .344f;
    // Drag area as the PD's .66 (VirtualDyno): Cd x .84 x width x height; Cd .27, .33, .27
    private static final float CDA_AD = .59f, CDA_JS = .70f, CDA_LF = .62f;
    /** Ids are saved and sent to the phone: never renamed. The figures (kerb weight) and their sources: docs/CAR_SPECS_ko.md. */
    private static final CarSpec[] ALL = {
        turbo("pd_kr", "14t_dct", "1.4 터보", 14, Trans.DCT, 7, -1),
        turbo("pd_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1),
        turbo("pd_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3),
        diesel("pd_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT),

        petrol("ad_kr", "16g_at", "1.6 가솔린", 16, Trans.AT, 6, GearRpm.A6GF1).fixed(0, 0, 50, 1250, R_AD, CDA_AD),
        petrol("ad_kr", "16g_mt", "1.6 가솔린", 16, Trans.MT, 6, -1).fixed(0, 0, 50, 1220, R_AD, CDA_AD),
        petrol("ad_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, GearRpm.A6GF1).fixed(0, 0, 50, 1305, R_AD, CDA_AD),
        turbo("ad_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1).fixed(6500, 6000, 50, 1380, R_40R18, CDA_AD),
        turbo("ad_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3).fixed(6500, 6000, 50, 1350, R_40R18, CDA_AD),
        diesel("ad_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT).fixed(0, 0, 50, 1350, R_AD, CDA_AD),
        diesel("ad_kr", "16d_mt", "1.6 디젤", 16, Trans.MT).fixed(0, 0, 50, 1325, R_AD, CDA_AD),
        lpi("ad_kr", "16l_at", "1.6 LPi", 16, Trans.AT).fixed(0, 0, 53, 1270, R_AD, CDA_AD),

        // the facelift, 더 뉴 아반떼: the usual 1.6 has the IVT (gears: the steps it makes up in M, never shown), no diesel manual; a weight or tank one source has: none
        petrol("adpe_kr", "16g_ivt", "1.6 가솔린", 16, Trans.IVT, 8, -1).fixed(0, 0, 47, 1250, R_AD, Float.NaN),
        petrol("adpe_kr", "16g_mt", "1.6 가솔린", 16, Trans.MT, 6, -1).fixed(0, 0, 47, 1230, R_AD, Float.NaN),
        turbo("adpe_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1).fixed(6500, 6000, Float.NaN, 0, Float.NaN, Float.NaN),
        turbo("adpe_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3).fixed(6500, 6000, Float.NaN, 0, Float.NaN, Float.NaN),
        diesel("adpe_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT).fixed(0, 0, Float.NaN, 0, R_AD, Float.NaN),
        lpi("adpe_kr", "16l_at", "1.6 LPi", 16, Trans.AT).fixed(0, 0, Float.NaN, 0, R_AD, Float.NaN),

        turbo("js_kr", "14t_dct", "1.4 터보", 14, Trans.DCT, 7, -1).fixed(0, 0, 50, 1285, R_40R18, CDA_JS),
        turbo("js_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1).fixed(6500, 6000, 50, 1300, R_40R18, CDA_JS),
        turbo("js_kr", "16t_mt", "1.6 터보", 16, Trans.MT, 6, GearRpm.M6CF3).fixed(6500, 6000, 50, 1270, R_40R18, CDA_JS),

        petrol("lffl_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, -1).fixed(0, 0, 70, 1460, R_LF, CDA_LF),
        turbo("lffl_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7UF1).fixed(0, 0, 70, 1465, R_LF, CDA_LF),
        turbo("lffl_kr", "20t_at", "2.0 터보", 20, Trans.AT, 8, GearRpm.A8LF1).fixed(0, 0, 70, 0, R_LF, CDA_LF),
        diesel("lffl_kr", "17d_dct", "1.7 디젤", 17, Trans.DCT).fixed(0, 0, 70, 1515, R_LF, CDA_LF),
        lpi("lffl_kr", "20l_at", "2.0 LPi", 20, Trans.AT).fixed(0, 0, 72, 1470, R_LF, CDA_LF),
        lpi("lffl_kr", "20l_mt", "2.0 LPi", 20, Trans.MT).fixed(0, 0, 72, 0, R_LF, CDA_LF),

        // no tank, weight, tyre or drag that two sources agree on, nor these boxes' ratios (docs/CAR_SPECS_ko.md)
        petrol("ig_kr", "24g_at", "2.4 가솔린", 24, Trans.AT, 6, -1),
        petrol("ig_kr", "30g_at", "3.0 가솔린", 30, Trans.AT, 8, -1),
        petrol("ig_kr", "33g_at", "3.3 가솔린", 33, Trans.AT, 8, -1),
        diesel("ig_kr", "22d_at", "2.2 디젤", 22, Trans.AT),
        lpi("ig_kr", "30l_at", "3.0 LPi", 30, Trans.AT),

        // 코나, two products of one car; its 7DCT is the i30's (Hyundai's ratios), its tyre, weight and drag have no two sources
        turbo("os_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1).fixed(0, 0, 50, 0, Float.NaN, Float.NaN),
        diesel("os_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT),
        turbo("os19_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, GearRpm.D7GF1).fixed(0, 0, 50, 0, Float.NaN, Float.NaN),
        diesel("os19_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT),
        // 투싼 TL 후기형
        diesel("tlfl_kr", "20d_at", "2.0 디젤", 20, Trans.AT),
        diesel("tlfl_kr", "16d_dct", "1.6 디젤", 16, Trans.DCT).fixed(0, 0, 62, 0, Float.NaN, Float.NaN),
        turbo("tlfl_kr", "16t_dct", "1.6 터보", 16, Trans.DCT, 7, -1).fixed(0, 0, 62, 0, Float.NaN, Float.NaN),
        // 베뉴
        petrol("qx_kr", "16g_ivt", "1.6 가솔린", 16, Trans.IVT, 8, -1).fixed(0, 0, 45, 0, Float.NaN, Float.NaN),
        petrol("qx_kr", "16g_mt", "1.6 가솔린", 16, Trans.MT, 6, -1).fixed(0, 0, 45, 0, Float.NaN, Float.NaN),
        // 싼타페 TM
        diesel("tm_kr", "20d_at", "2.0 디젤", 20, Trans.AT),
        diesel("tm_kr", "22d_at", "2.2 디젤", 22, Trans.AT).fixed(0, 0, 71, 0, Float.NaN, Float.NaN),
        turbo("tm_kr", "20t_at", "2.0 터보", 20, Trans.AT, 8, -1),
        // 그랜저 IG 후기형 (더 뉴 그랜저): no diesel was sold; the LPi tank is what it takes (80 % of 80 L)
        petrol("ig19_kr", "25g_at", "2.5 가솔린", 25, Trans.AT, 8, -1).fixed(0, 0, 70, 1575, Float.NaN, Float.NaN),
        petrol("ig19_kr", "33g_at", "3.3 가솔린", 33, Trans.AT, 8, -1).fixed(0, 0, 70, 1660, Float.NaN, Float.NaN),
        lpi("ig19_kr", "30l_at", "3.0 LPi", 30, Trans.AT).fixed(0, 0, 64, 1640, Float.NaN, Float.NaN),
        // i40, two products of one car
        petrol("vf_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, -1),
        diesel("vf_kr", "17d_dct", "1.7 디젤", 17, Trans.DCT),
        petrol("vfsd_kr", "20g_at", "2.0 가솔린", 20, Trans.AT, 6, -1),
        diesel("vfsd_kr", "17d_dct", "1.7 디젤", 17, Trans.DCT),
        // 맥스크루즈
        diesel("nc18_kr", "22d_at", "2.2 디젤", 22, Trans.AT),
        petrol("nc18_kr", "33g_at", "3.3 가솔린", 33, Trans.AT, 6, -1),
        // the hybrids: one row each. No weight: with the motor in it the 휠 다이노 would not be the engine's
        petrol("lfflhev_kr", "20h_at", "2.0 하이브리드", 20, Trans.AT, 6, -1),
        petrol("lfflphev_kr", "20p_at", "2.0 플러그인", 20, Trans.AT, 6, -1),
        petrol("aehev_kr", "16h_dct", "1.6 하이브리드", 16, Trans.DCT, 6, -1).fixed(0, 0, 45, 0, Float.NaN, Float.NaN),
        petrol("aephev_kr", "16p_dct", "1.6 플러그인", 16, Trans.DCT, 6, -1).fixed(0, 0, 43, 0, Float.NaN, Float.NaN),
        petrol("ighev_kr", "24h_at", "2.4 하이브리드", 24, Trans.AT, 6, -1),
        petrol("ighev19_kr", "24h_at", "2.4 하이브리드", 24, Trans.AT, 6, -1),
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
