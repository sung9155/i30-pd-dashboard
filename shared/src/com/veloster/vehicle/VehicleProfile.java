package com.veloster.vehicle;

/**
 * Powertrain variant of the same i30 PD head unit, used only to pick DISPLAY constants (redline, rpm scale, top gear,
 * shift-light range, whether an ignition-timing reading exists). The byte decode is identical for every variant; a
 * message a variant does not send simply never arrives and reads as a dash, because the head unit is receive-only.
 *
 * Verified only on the gasoline 7DCT car (eng.vmadmin.20260114.084130). The 6MT and 1.6 CRDi diesel values here are
 * from published specs, NOT from a capture: on a real diesel the engine's CAN ids differ, so which hscan function
 * slots carry rpm/coolant/boost — and whether a 6MT reports a gear at all — must be confirmed with a capture before
 * these are trusted. {@link Telemetry#profile()} auto-detects the variant from what actually arrives.
 */
public final class VehicleProfile {
    /** AT (torque converter) and IVT only from 설정 → 차 · 번호판 → 변속기 or the car table (CarModel); appended, the ordinals are in cache keys. */
    public enum Trans { DCT, MT, AT, IVT }
    public enum Fuel { PETROL, DIESEL }

    public final Fuel fuel;
    public final Trans trans;
    public float redline;            // rpm where the red zone / shift urgency begins; 설정 → RPM moves it (setRedline)
    public final int redlineDefault, redlineMin, redlineMax;
    public final float maxRpm;       // full-scale rpm for bars and gauges
    public final int topGear;        // highest gear; the shift cue never asks to upshift out of it
    public final int shiftMin, shiftMax, shiftDefault;  // adjustable shift-light target range
    public final boolean hasSpark;   // diesels have no ignition timing (EMS16 SPK_TIME)
    public final boolean turbo;      // false: no boost value (CarModel), tiles show engine load there
    public final String label;

    private VehicleProfile(Fuel fuel, Trans trans, boolean turbo) {
        this.fuel = fuel; this.trans = trans; this.turbo = turbo;
        // ponytail: AT = the AD's 6AT and IVT = 8 steps; an 8AT car gets its own top gear when it is in CarModel
        this.topGear = trans == Trans.MT || trans == Trans.AT ? 6 : trans == Trans.IVT ? 8 : 7;
        if (fuel == Fuel.DIESEL) {
            this.redlineDefault = 4600; this.redlineMin = 3500; this.redlineMax = 5000; this.maxRpm = 5500;
            // The petrol shift range scaled by the redline ratio (4600/6500), rounded to 100 rpm.
            this.shiftMin = 2100; this.shiftMax = 4700; this.shiftDefault = 4200;
            this.hasSpark = false;
        } else {
            this.redlineDefault = 6500; this.redlineMin = 5000; this.redlineMax = 7000; this.maxRpm = 8000;
            // 3000-6700: low enough for everyday shifting on the 1.6 T-GDi (torque plateau 1500-4500), up to the limiter.
            this.shiftMin = 3000; this.shiftMax = 6700; this.shiftDefault = 6000;
            this.hasSpark = true;
        }
        this.redline = this.redlineDefault;
        this.label = (fuel == Fuel.DIESEL ? "DIESEL" : "PETROL") + " " + (trans == Trans.MT ? "6MT" : trans == Trans.AT ? "6AT" : trans == Trans.IVT ? "IVT" : "7DCT");
    }

    /** Every fuel x gearbox x turbo, one shared instance each (the redline is set on all). */
    private static final int TRANS = Trans.values().length;   // before ALL (at uses it); values() copies the array each call, and every tick and frame asks for the profile
    private static final VehicleProfile[] ALL = new VehicleProfile[Fuel.values().length * TRANS * 2];
    static { for (Fuel f : Fuel.values()) for (Trans t : Trans.values()) for (int na = 0; na < 2; na++) ALL[at(f, t, na == 0)] = new VehicleProfile(f, t, na == 0); }
    private static int at(Fuel f, Trans t, boolean turbo) { return (f.ordinal() * TRANS + t.ordinal()) * 2 + (turbo ? 0 : 1); }

    public static final VehicleProfile PETROL_DCT = of(Fuel.PETROL, Trans.DCT);
    public static final VehicleProfile PETROL_MT  = of(Fuel.PETROL, Trans.MT);
    public static final VehicleProfile DIESEL_DCT = of(Fuel.DIESEL, Trans.DCT);
    public static final VehicleProfile DIESEL_MT  = of(Fuel.DIESEL, Trans.MT);
    /** The user's redline (0 = each profile's default), clamped per profile to 100 rpm steps; every view reads redline. */
    public static void setRedline(int rpm) {
        for (VehicleProfile p : ALL) p.redline = rpm <= 0 ? p.redlineDefault : ShiftGuide.clamp(rpm, p.redlineMin, p.redlineMax);
    }
    /** Highest shift target: the range top, but never past the redline. */
    public int shiftTop() { return Math.min(shiftMax, (int) redline); }

    public static VehicleProfile of(Fuel fuel, Trans trans) { return of(fuel, trans, true); }
    public static VehicleProfile of(Fuel fuel, Trans trans, boolean turbo) { return ALL[at(fuel, trans, turbo)]; }
    /** 설정 → 차 · 번호판 → 변속기 steps: 기본 (null) → DCT → 자동 → 무단 → 수동 → 기본. */
    public static Trans nextPick(Trans t) { return t == null ? Trans.DCT : t == Trans.DCT ? Trans.AT : t == Trans.AT ? Trans.IVT : t == Trans.IVT ? Trans.MT : null; }
    /** 변속기 name on screen (설정 → 진단). */
    public static String transName(Trans t) { return t == Trans.MT ? "수동" : t == Trans.AT ? "자동" : t == Trans.IVT ? "무단" : "DCT"; }
}
