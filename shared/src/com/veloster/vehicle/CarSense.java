package com.veloster.vehicle;

import com.veloster.i18n.UiText;
import com.veloster.vehicle.VehicleProfile.Fuel;
import com.veloster.vehicle.VehicleProfile.Trans;

/**
 * 차 구성 자동 인식 (owner 12-25: ask nothing): which rows of CarSpec this car can still be. The only place that decides it.
 *
 * tick() (car-engine thread, each state) reads what the engine and gearbox ECUs have sent since the start (Telemetry's Hints; no
 * request) and drops the rows it rules out. Evidence that would leave no row is not believed. The result of earlier drives
 * (load) narrows it at once; only evidence against that result for AGAINST_MS replaces it, so nothing on screen flips back and
 * forth. main (VehicleDash.engineMain) saves text() once dirty(). The user's pick beats all. The phone takes the car's text().
 * On the i30 PD the result is only named (설정, 오류 신고): its profile stays Telemetry's own detection.
 */
public final class CarSense {
    private CarSense() {}
    /** pit_vehicle_ui: the picked row's id ("" 자동); what was recognised ("pd_kr:16t_dct,16t_mt"), which the phone gets as SENT. */
    public static final String PICK = "spec_pick", SEEN = "spec_seen", SENT = "car_spec";
    static final long STEADY_MS = 3000, AGAINST_MS = 30000;

    private static String product = "";            // whose masks these are
    private static int known, now;                 // rows left by earlier drives and this one; by this drive alone
    private static volatile int mask, saved;       // what the screens use; what is in the preferences
    private static volatile int pick;              // the picked row's bit, 0 자동
    private static long steadyAt, againstAt = -1;
    private static volatile boolean read;          // load() was here: before it nothing is dirty (the first states can come sooner)

    private static int all() { return (1 << CarSpec.rows(product).length) - 1; }
    private static void car() {
        String p = CarModel.current().product; if (p.equals(product)) return;
        synchronized (CarSense.class) { if (p.equals(product)) return; product = p; pick = 0; known = now = mask = saved = all(); againstAt = -1; }
    }
    /** The rows still possible, a bit each (CarSpec.rows' order). */
    public static int mask() { car(); return pick != 0 ? pick : mask; }
    /** The only row left, or null. */
    static CarSpec row() { int m = mask(); return Integer.bitCount(m) == 1 ? CarSpec.rows(product)[Integer.numberOfTrailingZeros(m)] : null; }
    public static boolean picked() { car(); return pick != 0; }

    // ---- what every possible row shares (the profile of a car that is not the i30 PD) ----
    static Trans trans(Trans usual) {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(); Trans first = null; boolean has = false;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { if (first == null) first = r[i].trans; has |= r[i].trans == usual; }
        return first == null || has ? usual : first;   // several left: the car's usual one while it is possible
    }
    /** A transmission ECU to ask (ECU 번호): 1 every row left has one, 0 none has (a manual), -1 not told yet. */
    static int tcu() {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(); boolean auto = false, manual = false;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { if (r[i].trans == Trans.MT) manual = true; else auto = true; }
        return auto && !manual ? 1 : manual && !auto ? 0 : -1;
    }
    static Fuel fuel(Fuel seen) {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(); Fuel f = null;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { if (f != null && f != r[i].fuel) return seen; f = r[i].fuel; }
        return f == null ? seen : f;
    }
    /** Boost is shown: every row left is a petrol turbo (the diesel formula is the i30's 1.6, not theirs). */
    static boolean turbo() {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask();
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0 && (!r[i].turbo || r[i].fuel == Fuel.DIESEL)) return false;
        return true;
    }
    /** Every row left with this gearbox has so many gears (the IG's 6AT and 8AT differ by engine only). */
    static boolean all(Trans t, int gears) {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(); boolean any = false;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0 && r[i].trans == t) { if (r[i].gears != gears) return false; any = true; }
        return any;
    }
    /** The gearbox table all rows left share, -1 none. */
    static int box() {
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(), b = -1; boolean first = true;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { if (!first && b != r[i].box) return -1; b = r[i].box; first = false; }
        return b;
    }

    // ---- recognising ----
    private static boolean keeps(CarSpec s, int k, Telemetry.Hints h, GearRatios learned) {
        switch (k) {
            case 0: return h.fuel == null || s.fuel == h.fuel;
            case 1: return !h.lever || s.trans != Trans.MT;
            case 2: return !h.noLever || s.trans == Trans.MT;
            case 3: return h.dct == 0 || (s.trans == Trans.DCT) == (h.dct > 0);
            case 4: return h.vol == 0 || s.cc10 == h.vol || (s.cc10 == 14 || s.cc10 > 20) && s.cc10 == h.vol + 1;   // 1353 cc, 2199, 2359, 2999: rounded or cut off
            case 5: return s.gears >= h.top;
            case 6: return !h.boost || s.turbo;
            case 7: return !h.noBoost || h.boost || !s.turbo;
            case 8: return h.box == null || !ivt() || s.trans == h.box;   // only where the IVT was sold: the other cars are told as before
            default: return s.box < 0 || !GearRpm.rulesOut(s.box, learned);
        }
    }
    private static final int KINDS = 10;
    private static boolean ivt() { for (CarSpec s : CarSpec.rows(product)) if (s.trans == Trans.IVT) return true; return false; }
    static int rowsFor(Telemetry.Hints h, GearRatios learned) {
        CarSpec[] r = CarSpec.rows(product); int m = all();
        for (int k = 0; k < KINDS; k++) { int n = 0; for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0 && keeps(r[i], k, h, learned)) n |= 1 << i;
            // ratios that fit no table (learned wrong, a slipping clutch) do not make the one row without a table the answer
            if (n != 0 && !(k == KINDS - 1 && n != m && Integer.bitCount(n) == 1 && r[Integer.numberOfTrailingZeros(n)].box < 0)) m = n; }
        return m;
    }
    /** Each state, car-engine thread. learned: this car's ratios (null: not used). */
    static void tick(Telemetry.Hints h, GearRatios learned, long t) {
        car(); if (all() == 0) return;
        synchronized (CarSense.class) {
            int e = rowsFor(h, learned); if (e != now) { now = e; steadyAt = t; }
            if ((known & e) != 0) { againstAt = -1; if (t - steadyAt >= STEADY_MS) known &= e; }
            else if (againstAt < 0) againstAt = t;
            else if (t - againstAt >= AGAINST_MS && t - steadyAt >= STEADY_MS) { known = e; againstAt = -1; }
            show();
        }
    }
    private static void show() {
        int m = known; Trans old = Telemetry.transPick; if (old != null) { CarSpec[] r = CarSpec.rows(product); int n = 0; for (int i = 0; i < r.length; i++) if (r[i].trans == old) n |= 1 << i; if ((m & n) != 0) m &= n; else if (n != 0) m = n; }
        mask = m;
    }

    // ---- kept, picked, sent ----
    /** Something was recognised that is not saved yet; text() then goes to SEEN and saved() is called. */
    public static boolean dirty() { car(); return read && known != saved; }
    public static synchronized String seen() { saved = known; return ids(known); }
    private static String ids(int m) {
        StringBuilder b = new StringBuilder(product).append(':'); CarSpec[] r = CarSpec.rows(product); int n = 0;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { if (n++ > 0) b.append(','); b.append(r[i].id); }
        return b.toString();
    }
    private static int bits(String text) {
        if (text == null || !text.startsWith(product + ":")) return 0;
        int m = 0; CarSpec[] r = CarSpec.rows(product); String l = "," + text.substring(product.length() + 1) + ",";
        for (int i = 0; i < r.length; i++) if (l.contains("," + r[i].id + ",")) m |= 1 << i;
        return m;
    }
    /** The settings: the pick, what earlier drives recognised, and the 변속기 setting from before (a gearbox one row has is
     *  that row; one that several have keeps only those; one this car was never sold with is not used). */
    public static synchronized void load(String id, String seen, Trans before) {
        car(); read = true; int s = bits(seen); if (s != 0) { known = saved = s; }
        pick = id == null || id.isEmpty() ? 0 : bits(product + ":" + id); Telemetry.transPick = null;
        if (pick == 0 && (id == null || id.isEmpty()) && before != null) {
            CarSpec[] r = CarSpec.rows(product); int n = 0; for (int i = 0; i < r.length; i++) if (r[i].trans == before) n |= 1 << i;
            if (Integer.bitCount(n) == 1) pick = n; else if (n != 0) Telemetry.transPick = before;
        }
        show();
    }
    /** Picked in the settings: a row, or null for 자동. The setting from before is done with. */
    public static synchronized void pick(CarSpec s) { car(); Telemetry.transPick = null; pick = s == null ? 0 : bits(product + ":" + s.id); show(); }
    /** The phone: the car's result as it came (null: an older car app, every row possible). */
    public static synchronized void remote(String text) { car(); int m = bits(text); pick = 0; Telemetry.transPick = null; known = saved = m == 0 ? all() : m; show(); }
    /** The result for the phone. */
    public static String text() { return ids(mask()); }
    /** Tests: nothing recognised, saved or picked. */
    static synchronized void reset() { product = ""; read = false; car(); }

    /** The settings row: "1.6 터보 · 7단 DCT", what the rows left share ("1.6 터보", "7단 DCT"), or 확인 중. */
    public static String name() {
        CarSpec s = row(); if (s != null) return s.name();
        CarSpec[] r = CarSpec.rows(CarModel.current().product); int m = mask(); String e = null, g = null;
        for (int i = 0; i < r.length; i++) if ((m >> i & 1) != 0) { e = e == null || e.equals(r[i].engine) ? r[i].engine : ""; g = g == null || g.equals(r[i].gearbox) ? r[i].gearbox : ""; }
        if (e == null) return "—";
        return UiText.t(!e.isEmpty() ? e : !g.isEmpty() ? g : "확인 중");
    }
    /** One line for the error report: "js_kr 16t_dct auto (vol 16 chr 4 tcu 11/7 std 350)": the raw numbers tell an unproven one. */
    public static String line(Telemetry d) {
        String t = text(); return t.replace(':', ' ') + (pick != 0 ? " pick" : Telemetry.transPick != null ? " auto, was " + Telemetry.transPick : " auto") + (d == null ? "" : " (" + d.hints().raw() + ")");
    }
}
