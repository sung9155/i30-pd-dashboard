package com.veloster.vehicle;

/**
 * Which car this head unit is set up for: Build.PRODUCT (onebin <car>_kr, ro.product.name). The same D-Audio Plus
 * software runs in other Hyundai cars; only the table below decides what this app does there (owner 12-22, item 398).
 *
 * FULL   the verified car (i30 PD): every value as before.
 * TRIAL  same firmware image and the same hscan slot table as the PD (AD: hyundaiA, Can2BPDMessage, VCRMSPEC bit 1),
 *        no capture yet: hscan values only, no OBD (the PD's mode 22 formulas are the 1.6 T-GDi's), 시험 in 진단.
 * RECORD any other product: nothing decoded, every value '—'. The installers still make a 진단 기록 and a 주행 기록.
 *
 * trans: the 변속기 default (설정 → 차 · 번호판 → 변속기); null = detect from the signals (the PD's DCT / 6MT).
 * turbo: false = no boost value; tiles show engine load where boost was.
 * logo: drawn where "i30 PD" is (header logo, intro, the phone's bar), in the same lettering (owner 12-22: app name and
 *       icon stay, only the on-screen logo follows the car; the code only, "AD" / "JS", no model name); "" for any other
 *       car: the place stays empty. name: the model name for 진단 and the installers.
 * ponytail: two rows, no slot map; a car with another table (JS: EMS20 at 0x22) gets one with its first capture.
 */
public final class CarModel {
    public static final int FULL = 0, TRIAL = 1, RECORD = 2;
    public final String product, name, logo;
    public final int mode;
    public final VehicleProfile.Trans trans;
    public final boolean turbo;

    /** Short names by Build.PRODUCT (onebin <car>/mobis.prop, V141: hyundaiA pd · ad, hyundaiB js · lffl* · os, hyundaiF
     *  adpe · jsn · os19): 진단 and the installers. nc18 is not named: not sure which car. */
    private static final String[][] NAMES = {{"pd_kr", "i30 PD"}, {"ad_kr", "아반떼 AD"}, {"adpe_kr", "아반떼 AD 후기형"},
        {"js_kr", "벨로스터 JS"}, {"jsn_kr", "벨로스터 N"}, {"os_kr", "코나"}, {"os19_kr", "코나"},
        {"lffl_kr", "쏘나타"}, {"lfflhev_kr", "쏘나타 HEV"}, {"lfflphev_kr", "쏘나타 PHEV"}};
    static String known(String product) { for (String[] n : NAMES) if (n[0].equals(product)) return n[1]; return ""; }
    /** The logo: the PD's as before, the AD (early and facelift) "AD", the Veloster 1.6 "JS" (owner 12-22), else none. */
    static String logo(String product) {
        return "pd_kr".equals(product) ? "i30 PD" : "ad_kr".equals(product) || "adpe_kr".equals(product) ? "AD" : "js_kr".equals(product) ? "JS" : "";
    }

    private CarModel(String product, String name, int mode, VehicleProfile.Trans trans, boolean turbo) {
        this.product = product; this.name = name; this.logo = logo(product); this.mode = mode; this.trans = trans; this.turbo = turbo;
    }

    static final CarModel PD = new CarModel("pd_kr", "i30 PD", FULL, null, true);
    // AD 1.6 GDi 6AT is the common trim (NA); a Sport (1.6 T 7DCT / 6MT) owner picks 변속기 and still sees load, not boost.
    static final CarModel AD = new CarModel("ad_kr", "아반떼 AD", TRIAL, VehicleProfile.Trans.AT, false);

    public static CarModel of(String product) {
        if (PD.product.equals(product)) return PD;
        if (AD.product.equals(product)) return AD;
        String p = String.valueOf(product), n = known(p);
        return new CarModel(p, n.isEmpty() ? p : n, RECORD, null, true);
    }

    private static volatile CarModel now = PD;   // host tests and the phone: the PD
    public static CarModel current() { return now; }
    /** The app sets it from Build.PRODUCT before reading any value (VehicleDash.loadFloat, HscanDataClient.start). */
    public static void use(String product) { if (!now.product.equals(product)) now = of(product); }

    /** hscan values are read and shown (FULL, TRIAL). */
    public boolean decodes() { return mode != RECORD; }
    /** For logs and 진단: "pd_kr full". */
    public String tag() { return product + (mode == FULL ? " full" : mode == TRIAL ? " trial" : " record"); }
}
