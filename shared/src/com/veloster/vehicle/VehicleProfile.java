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
    public int redlineDefault;       // the PD's by fuel; another car's from CarSpec (follow), past the scale (unknown) while not known
    public final int redlineBase, redlineMin, redlineMax;
    public final float maxRpm;       // full-scale rpm for bars and gauges
    public final int topGear;        // highest gear; the shift cue never asks to upshift out of it; 0 on an IVT: it has none, so no screen shows one
    public final int shiftMin, shiftMax, shiftBase;  // adjustable shift-light target range
    public int shiftDefault;
    public final boolean hasSpark;   // diesels have no ignition timing (EMS16 SPK_TIME)
    public final boolean turbo;      // false: no boost value (CarModel), tiles show engine load there
    public final String label;

    private VehicleProfile(Fuel fuel, Trans trans, boolean turbo) { this(fuel, trans, turbo, 0); }
    private VehicleProfile(Fuel fuel, Trans trans, boolean turbo, int gears) {
        this.fuel = fuel; this.trans = trans; this.turbo = turbo;
        // the only automatic with a turbo is the LF 2.0 T-GDi's 8AT (CarSpec); gears: another number than usual, the Grandeur IG's 8AT, the Ioniq's 6DCT
        this.topGear = gears > 0 ? gears : trans == Trans.MT || trans == Trans.AT && !turbo ? 6 : trans == Trans.AT ? 8 : trans == Trans.IVT ? 0 : 7;
        if (fuel == Fuel.DIESEL) {
            this.redlineBase = 4600; this.redlineMin = 3500; this.redlineMax = 5000; this.maxRpm = 5500;
            // The petrol shift range scaled by the redline ratio (4600/6500), rounded to 100 rpm.
            this.shiftMin = 2100; this.shiftMax = 4700; this.shiftBase = 4200;
            this.hasSpark = false;
        } else {
            this.redlineBase = 6500; this.redlineMin = 5000; this.redlineMax = 7000; this.maxRpm = 8000;
            // 3000-6700: low enough for everyday shifting on the 1.6 T-GDi (torque plateau 1500-4500), up to the limiter.
            this.shiftMin = 3000; this.shiftMax = 6700; this.shiftBase = 6000;
            this.hasSpark = true;
        }
        this.redline = this.redlineDefault = this.redlineBase; this.shiftDefault = this.shiftBase;
        this.label = (fuel == Fuel.DIESEL ? "DIESEL" : "PETROL") + " " + (trans == Trans.MT ? "6MT" : trans == Trans.AT ? topGear + "AT" : trans == Trans.IVT ? "IVT" : topGear + "DCT");
    }

    /** Every fuel x gearbox x turbo, one shared instance each (the redline is set on all). */
    private static final int TRANS = Trans.values().length;   // before ALL (at uses it); values() copies the array each call, and every tick and frame asks for the profile
    private static final VehicleProfile[] ALL = new VehicleProfile[Fuel.values().length * (TRANS * 2 + 2)];   // the last ones: an 8AT, then a 6DCT, without a turbo, by fuel
    static { for (Fuel f : Fuel.values()) for (Trans t : Trans.values()) for (int na = 0; na < 2; na++) ALL[at(f, t, na == 0)] = new VehicleProfile(f, t, na == 0);
        for (Fuel f : Fuel.values()) { ALL[eight(f)] = new VehicleProfile(f, Trans.AT, false, 8); ALL[six(f)] = new VehicleProfile(f, Trans.DCT, false, 6); } }
    private static int eight(Fuel f) { return Fuel.values().length * TRANS * 2 + f.ordinal(); }
    private static int six(Fuel f) { return eight(f) + Fuel.values().length; }
    private static int at(Fuel f, Trans t, boolean turbo) { return (f.ordinal() * TRANS + t.ordinal()) * 2 + (turbo ? 0 : 1); }

    public static final VehicleProfile PETROL_DCT = of(Fuel.PETROL, Trans.DCT);
    public static final VehicleProfile PETROL_MT  = of(Fuel.PETROL, Trans.MT);
    public static final VehicleProfile DIESEL_DCT = of(Fuel.DIESEL, Trans.DCT);
    public static final VehicleProfile DIESEL_MT  = of(Fuel.DIESEL, Trans.MT);
    /** The user's redline (0 = each profile's default), clamped per profile to 100 rpm steps; every view reads redline. */
    public static synchronized void setRedline(int rpm) {
        user = rpm; specRed = specRed();
        for (VehicleProfile p : ALL) {
            p.redlineDefault = specRed < 0 ? p.redlineBase : specRed == 0 ? p.none() : ShiftGuide.clamp(specRed, p.redlineMin, p.redlineMax);
            p.shiftDefault = specRed < 0 ? p.shiftBase : specRed == 0 ? p.none() : ShiftGuide.clamp(specRed - (p.redlineBase - p.shiftBase), p.shiftMin, p.shiftMax);
            p.redline = rpm <= 0 ? p.redlineDefault : ShiftGuide.clamp(rpm, p.redlineMin, p.redlineMax);
        }
    }
    /** Not known (a car whose spec has no redline two sources agree on): just past the scale, so no red zone, no shift cue, "—" as text. */
    private int none() { return (int) maxRpm + 1; }
    public boolean unknown(float rpm) { return rpm > maxRpm; }
    public String rpmText(float rpm) { return unknown(rpm) ? "—" : String.valueOf((int) rpm); }
    private static volatile int user, specRed = -1;
    /** The car's own redline: -1 the i30 PD (the values above, as always), 0 not known, else rpm (CarSpec). */
    private static int specRed() { return CarModel.current() == CarModel.PD ? -1 : CarSpec.redline(); }
    /** Each engine tick and each cfg line on the phone: the powertrain was recognised or picked since, so the values that hang on it move. */
    public static void follow() { if (specRed() != specRed) setRedline(user); VirtualDyno.follow(); }
    /** Highest shift target: the range top, but never past the redline. */
    public int shiftTop() { return Math.min(shiftMax, (int) redline); }
    /** Where 설정's − / + starts from: the value on screen, the class's usual one while that reads "—". */
    public int redlineFrom() { return unknown(redline) ? redlineBase : (int) redline; }

    public static VehicleProfile of(Fuel fuel, Trans trans) { return of(fuel, trans, true); }
    public static VehicleProfile of(Fuel fuel, Trans trans, boolean turbo) { return ALL[at(fuel, trans, turbo)]; }
    /** The car's own (Telemetry, the phone's RemoteState): with the turbo and the gears CarSpec's rows leave it. */
    static VehicleProfile car(Fuel fuel, Trans trans) {
        boolean turbo = CarModel.current().turbo(); return trans == Trans.AT && !turbo && CarSense.all(trans, 8) ? ALL[eight(fuel)] : trans == Trans.DCT && !turbo && CarSense.all(trans, 6) ? ALL[six(fuel)] : of(fuel, trans, turbo);
    }
    /** 변속기 name on screen (설정 → 진단). */
    public static String transName(Trans t) { return t == Trans.MT ? "수동" : t == Trans.AT ? "자동" : t == Trans.IVT ? "무단" : "DCT"; }
}
