package com.veloster.vehicle;

/**
 * Which car this head unit is set up for: Build.PRODUCT (onebin <car>_kr, ro.product.name). The same D-Audio Plus
 * software runs in other Hyundai cars; only the table below decides what this app does there (owner 12-22, item 398).
 *
 * FULL   the verified car (i30 PD): every value as before.
 * TRIAL  same firmware image and the same hscan slot table as the PD (AD: hyundaiA, Can2BPDMessage, VCRMSPEC bit 1),
 *        no capture yet: hscan values only, no OBD (the PD's mode 22 formulas are the 1.6 T-GDi's), 시험 in 진단.
 *        The JS too (owner 12-25: open it, wrong values are fine): its own table (slot), 1.6 T-GDi with the 7DCT or the 6MT.
 *        The LF, the AD facelift and the Grandeur IG as well: their own tables. So the Kona, the Tucson TL facelift, the Venue and the
 *        Santa Fe TM (owner 12-28): each one's table is told from its own image's product features, never guessed. The Grandeur IG
 *        facelift too (owner 12-28). The i40, the Maxcruz and the LF and Ioniq hybrids (owner 12-30, item 554): messages of their own, so only
 *        what the stock parser reads is read (docs/OTHER_CARS_ko.md). The Grandeur IG hybrids, early and facelift (owner 12-31), the same way.
 * RECORD any other product: nothing decoded, every value '—'. The installers still make a 진단 기록 and a 주행 기록.
 *
 * trans, turbo: what the car is taken for until CarSense has recognised its engine and gearbox (CarSpec's rows); trans null =
 *        detect from the signals (the PD's DCT / 6MT); turbo false = no boost value, tiles show engine load there.
 * logo: drawn where "i30 PD" is (header logo, intro, the phone's bar), in the same lettering (owner 12-22: app name and
 *       icon stay, only the on-screen logo follows the car; the code only, "AD" / "JS", no model name); "" for any other
 *       car: the place stays empty. name: the model name for 진단 and the installers.
 * The Veloster N is another product (jsn_kr, onebin id 0x57; the JS 0x18) with the upstream app: RECORD here. Its
 * ro.product.vcrm.model is "js" as well, so only ro.product.name tells the two apart.
 */
public final class CarModel {
    public static final int FULL = 0, TRIAL = 1, RECORD = 2;
    /** Messages the PD does not have, by numbers no frame can carry (a slot is one byte; slot(), the decoder, Telemetry.hscanPd): the Grandeur IG's gateway ones. */
    public static final int GW_ODO = 0x100, GW_SPEED = 0x101, GW_RANGE = 0x102;
    /** The older 1B messages (i40, Maxcruz: CLU1, CLU3, ESP2, TCU1, TCU2, GWAY2, and the ABS lamp of TCS5) and EMS1 of a car whose torque base is not
     *  the PD's (B1_EMS1 with the load, HEV_RPM without: nothing in the stock parser says the Ioniq has it there). */
    public static final int B1_CLU1 = 0x103, B1_CLU3 = 0x104, B1_ESP2 = 0x105, B1_TCU1 = 0x106, B1_TCU2 = 0x107, B1_GWAY2 = 0x108, ABS_LAMP = 0x109, B1_EMS1 = 0x10a;
    /** The hybrids' own: EMS1 (rpm), EMS2 (pedal), EMS3 (coolant), HEV_CP5 (range), DATC1 (outside temperature), TCU11 (lever; HEV_GEAR with the gear in). */
    public static final int HEV_RPM = 0x10b, HEV_PEDAL = 0x10c, HEV_COOLANT = 0x10d, HEV_RANGE = 0x10e, HEV_OUTSIDE = 0x10f, HEV_LEVER = 0x110, HEV_GEAR = 0x111;
    public final String product, name, logo;
    public final int mode;
    public final VehicleProfile.Trans trans;
    private final boolean turbo;
    /** This car's slot to the PD's, -1 = not on the PD; null: the PD's as they are (slots). */
    private final int[] at;

    /** Short names by Build.PRODUCT (onebin <car>/mobis.prop, V141: hyundaiA pd · ad, hyundaiB js · lffl* · os · nc18, hyundaiC
     *  tlfl · qx · tm · osev, hyundaiD ig · ighev, hyundaiF adpe · jsn · os19, hyundaiG ig19 · ighev19): 진단 and the installers. */
    private static final String[][] NAMES = {{"pd_kr", "i30 PD"}, {"ad_kr", "아반떼 AD"}, {"adpe_kr", "아반떼 AD 후기형"},
        {"js_kr", "벨로스터 JS"}, {"jsn_kr", "벨로스터 N"}, {"os_kr", "코나"}, {"os19_kr", "코나"},
        {"lffl_kr", "쏘나타 뉴 라이즈"}, {"lfflhev_kr", "쏘나타 HEV"}, {"lfflphev_kr", "쏘나타 PHEV"},
        {"ig_kr", "그랜저 IG"}, {"ighev_kr", "그랜저 IG HEV"}, {"ig19_kr", "그랜저 IG 후기형"}, {"ighev19_kr", "그랜저 IG 후기형 HEV"},
        {"tlfl_kr", "투싼 TL 후기형"}, {"qx_kr", "베뉴"}, {"tm_kr", "싼타페 TM"}, {"osev_kr", "코나 EV"},
        {"aeev_kr", "아이오닉 EV"}, {"aehev_kr", "아이오닉 HEV"}, {"aephev_kr", "아이오닉 PHEV"}, {"vf_kr", "i40"}, {"vfsd_kr", "i40"}, {"nc18_kr", "맥스크루즈"}};
    static String known(String product) { for (String[] n : NAMES) if (n[0].equals(product)) return n[1]; return ""; }
    /** The logo: the PD's as before, the AD (early and facelift) "AD", the Veloster 1.6 "JS" (owner 12-22), every other 시험 car its code, else none. */
    private static final String[][] LOGOS = {{"pd_kr", "i30 PD"}, {"ad_kr", "AD"}, {"adpe_kr", "AD"}, {"js_kr", "JS"}, {"lffl_kr", "LF"}, {"ig_kr", "IG"},
        {"os_kr", "OS"}, {"os19_kr", "OS"}, {"tlfl_kr", "TL"}, {"qx_kr", "QX"}, {"tm_kr", "TM"}, {"ig19_kr", "IG"},
        {"vf_kr", "VF"}, {"vfsd_kr", "VF"}, {"nc18_kr", "NC"}, {"lfflhev_kr", "LF"}, {"lfflphev_kr", "LF"}, {"aehev_kr", "AE"}, {"aephev_kr", "AE"}, {"ighev_kr", "IG"}, {"ighev19_kr", "IG"}};
    static String logo(String product) { for (String[] l : LOGOS) if (l[0].equals(product)) return l[1]; return ""; }

    /** 설정 → 차 · 번호판 → 앱 아이콘 (owner 12-25): the picture that stands for this app in 내 앱 (its 계기판 card) and on the phone's update
     *  page. Never the launcher's: that entry is DashboardActivity's own, i30, and nothing is ever switched on or off (docs/CAR_SPECS_ko.md).
     *  Drawable iconFile(), the phone's car_icon_<this>.png. First: every car without a logo, an older car app, a name not known here. */
    public static final String[] ICONS = {"i30", "ad", "js", "lf", "ig", "os", "tl", "qx", "tm"};
    /** Preference (pit_vehicle_ui, a setting like any other): one of ICONS, "" or anything else = 자동. */
    public static final String ICON_KEY = "app_icon";
    /** Car: ICON_KEY's value. Phone: what the car says it shows (cfg car_icon), "" = an older car. */
    public static volatile String iconPick = "";
    private static boolean isIcon(String s) { for (String k : ICONS) if (k.equals(s)) return true; return false; }
    public static String icon(String product) { String l = logo(product).toLowerCase(java.util.Locale.US); return isIcon(l) ? l : ICONS[0]; }
    /** The picture shown: the picked one, else the car's. */
    public static String icon(String pick, String product) { return isIcon(pick) ? pick : icon(product); }
    public static String iconFile(String icon) { return "ic_launcher" + (icon.equals(ICONS[0]) ? "" : "_" + icon); }
    /** The choices after 자동: this car's own first, the rest as in ICONS. */
    public static String[] iconOrder(String product) {
        String[] r = new String[ICONS.length]; int n = 0; r[n++] = icon(product);
        for (String k : ICONS) if (!k.equals(r[0])) r[n++] = k;
        return r;
    }

    private CarModel(String product, String name, int mode, VehicleProfile.Trans trans, boolean turbo, int[] at) {
        this.product = product; this.name = name; this.logo = logo(product); this.mode = mode; this.trans = trans; this.turbo = turbo; this.at = at;
    }
    /** A car's table from {its slot, the PD's} pairs; a slot not named is dropped. */
    private static int[] slots(int... pairs) {
        int[] r = new int[256]; java.util.Arrays.fill(r, -1); for (int i = 0; i < pairs.length; i += 2) r[pairs[i]] = pairs[i + 1]; return r;
    }
    /** The stock parser's Can2BJSMessage against Can2BPDMessage (V141): CLU15 (0x52A, 8 bytes) is put in at 0x21, so EMS20 is at 0x22,
     *  ACU11 at 0x23 and ACU13 at 0x28; every other message has the PD's slot, CAN id and length. */
    private static int[] js() { int[] r = new int[256]; for (int i = 0; i < 256; i++) r[i] = i; r[0x21] = -1; r[0x22] = 0x21; return r; }
    /** Can2BLFFLMessage (picked for a product "lf..fl.." without com.hkmc.software.vcrm), by CAN id. The boost and DPF frame (0x5CE) is at
     *  0x1e, WHL_SPD11 at 0x26 is not on the PD. The stock parser reads both tables' frames with the same code (Can2BCsm), so the bits
     *  are the PD's. */
    private static final int[] LF_AT = slots(0x00, 0x00, 0x01, 0x01, 0x02, 0x02, 0x03, 0x03, 0x04, 0x04, 0x05, 0x05, 0x06, 0x06, 0x07, 0x07,
        0x08, 0x08, 0x09, 0x09, 0x0a, 0x0a, 0x0b, 0x0b, 0x0c, 0x0c, 0x0d, 0x0d, 0x0e, 0x10, 0x0f, 0x11, 0x10, 0x12, 0x11, 0x13, 0x12, 0x14, 0x13, 0x15,
        0x14, 0x17, 0x15, 0x18, 0x16, 0x19, 0x17, 0x1a, 0x18, 0x1b, 0x19, 0x1c, 0x1a, 0x1d, 0x1b, 0x1e, 0x1c, 0x1f, 0x1d, 0x20, 0x1e, 0x0e, 0x1f, 0x0f,
        0x20, 0x16, 0x21, 0x21, 0x22, 0x22, 0x25, 0x25, 0x27, 0x27);
    /** Can2B20JFPEMessage (hyundaiF: com.hkmc.software.vcrm with a product "adpe.."), by CAN id; ids, lengths and the parser (Can2BCsm) are
     *  the PD's. The slots are the Veloster N's (Can2B20JSNMessage), so its 0x07, 0x23, 0x53, 0x5a, 0x6e are the ones the upstream app reads.
     *  hyundaiC (2026-01-14): the Tucson TL facelift and the Venue are given the same message (com.hkmc.software.vcrm, no 2A feature); the
     *  Santa Fe TM Can2A20Message (vcrm makes its 2A feature 2B): every message the PD has is at the same slot there, only SAS11 is a byte longer (size). */
    private static final int[] ADPE_AT = slots(0x07, 0x00, 0x09, 0x01, 0x10, 0x02, 0x11, 0x03, 0x12, 0x04, 0x1a, 0x05, 0x1b, 0x06, 0x1d, 0x07, 0x20, 0x08,
        0x73, 0x09, 0x22, 0x0a, 0x23, 0x0b, 0x24, 0x0c, 0x26, 0x0d, 0x28, 0x0e, 0x29, 0x0f, 0x2b, 0x10, 0x2d, 0x11, 0x2e, 0x12, 0x30, 0x13, 0x31, 0x14,
        0x41, 0x15, 0x42, 0x16, 0x44, 0x17, 0x75, 0x18, 0x53, 0x19, 0x55, 0x1a, 0x5c, 0x1b, 0x5d, 0x1c, 0x5e, 0x1d, 0x5f, 0x1e, 0x60, 0x1f, 0x66, 0x20,
        0x76, 0x21, 0x77, 0x22, 0x79, 0x27);

    /** Can2AIGMessage (hyundaiD V141: can type 2A, no com.hkmc.software.vcrm, isChange2AMessageDLC), by CAN id; ids and lengths of the ones the PD
     *  has are the PD's, and its parser (Can2ACsm) takes the same bits. No CLU11 / 12 / 13, MDPS11 or LKAS: the gateway's messages carry the
     *  odometer, the speed and the range (GW_*); drive mode, average fuel and steering torque are nowhere. The Kona's too (hyundaiB os_kr, hyundaiF
     *  os19_kr: the 2A feature without vcrm, isChange2AMessageDLC). */
    private static final int[] IG_AT = slots(0x00, 0x00, 0x02, GW_ODO, 0x03, GW_SPEED, 0x06, GW_RANGE, 0x07, 0x01, 0x08, 0x05, 0x09, 0x06, 0x0a, 0x10, 0x0b, 0x08,
        0x0c, 0x09, 0x0d, 0x0a, 0x0e, 0x0b, 0x0f, 0x0c, 0x10, 0x0d, 0x11, 0x0e, 0x12, 0x0f, 0x13, 0x11, 0x14, 0x12, 0x15, 0x13, 0x16, 0x14, 0x17, 0x18,
        0x18, 0x19, 0x19, 0x1a, 0x1a, 0x1b, 0x1b, 0x1c, 0x1c, 0x1d, 0x1d, 0x1e, 0x1e, 0x1f, 0x1f, 0x20, 0x21, 0x21, 0x22, 0x22, 0x24, 0x25, 0x26, 0x27);

    /** Can2B20DH19Message (hyundaiG V141, 2026-01-14: com.hkmc.software.vcrm makes its 2A feature 2B, a product "ig19.." is given the DH19 table),
     *  by CAN id: the AD facelift's slots but ACU13's. Its parser (Can2BPCANCsm) takes the PD's bits from the messages both have, and does not
     *  read CLU11 / 12 / 13: speed, odometer and range come from the gateway as on the early IG (GW_*), so those slots are dropped here too. */
    private static final int[] IG19_AT = ig19();
    private static int[] ig19() { int[] r = ADPE_AT.clone(); r[0x10] = r[0x11] = r[0x12] = -1; r[0x78] = GW_ODO; r[0x79] = GW_SPEED; r[0x7b] = GW_RANGE; r[0x7f] = 0x27; return r; }

    // The six of 12-30: ids, lengths and slots are the stock parser's (V141) and agree with the micom tables REVIA read out of the same cars'
    // firmware (REVIA © 2026 reikop, https://github.com/reikop/revia, 78b137f). The bits are the stock parser's; where REVIA has others, not REVIA's.
    /** Can1BVFMessage, i40. EMS2 is taken as the PD's EMS12, EMS4 as its EMS14, FATC1 as its FATC11 (the bits read are the same). */
    private static final int[] VF_AT = slots(0x02, B1_CLU1, 0x04, B1_CLU3, 0x09, B1_EMS1, 0x0a, 0x09, 0x12, B1_ESP2, 0x13, 0x14, 0x14, B1_GWAY2, 0x19, 0x19,
        0x1b, ABS_LAMP, 0x1c, B1_TCU1, 0x1d, B1_TCU2, 0x23, 0x0a);
    /** Can1BMessage, Maxcruz. */
    private static final int[] NC_AT = slots(0x02, B1_CLU1, 0x04, B1_CLU3, 0x09, B1_EMS1, 0x0a, 0x09, 0x10, B1_ESP2, 0x11, 0x14, 0x12, B1_GWAY2, 0x17, 0x19,
        0x19, ABS_LAMP, 0x1a, B1_TCU1, 0x1b, B1_TCU2, 0x1f, 0x0a);
    /** Can2APHEVMessage, the LF hybrid and plug-in. CGW1, EPB11 and TCS15 are the PD's; the speed is the cluster's (HEV_CP2), so it stays with the engine off. */
    private static final int[] LFHEV_AT = slots(0x04, 0x01, 0x05, HEV_OUTSIDE, 0x07, B1_EMS1, 0x08, HEV_PEDAL, 0x09, HEV_COOLANT, 0x0b, 0x12, 0x15, GW_ODO,
        0x16, GW_SPEED, 0x17, HEV_RANGE, 0x23, 0x1c, 0x24, HEV_LEVER);
    /** Can2AAEHEVMessage / Can2AAEPHEVMessage, the Ioniq hybrid and plug-in. Its parser reads neither the doors nor the outside temperature: dropped. */
    private static final int[] AEHEV_AT = slots(0x01, 0x00, 0x09, HEV_RPM, 0x0a, HEV_PEDAL, 0x0b, HEV_COOLANT, 0x15, GW_ODO, 0x16, GW_SPEED, 0x17, HEV_RANGE, 0x1f, ABS_LAMP, 0x20, HEV_GEAR);
    private static final int[] AEPHEV_AT = slots(0x01, 0x00, 0x09, HEV_RPM, 0x0a, HEV_PEDAL, 0x0b, HEV_COOLANT, 0x15, GW_ODO, 0x16, GW_SPEED, 0x17, HEV_RANGE, 0x20, ABS_LAMP, 0x21, HEV_GEAR);
    /** Can2AIGHEVMessage, the Grandeur IG hybrid before and after the facelift (hyundaiD ighev, hyundaiG ighev19, V141: the facelift's file list takes
     *  com.hkmc.software.vcrm out again, so both are 2A, model "ig" with the hybrid feature). Both micoms copy the same messages, by CAN id. The Ioniq's
     *  parser with the Ioniq's slots, but on this car it takes only the gear TCU11 aims at, not the one in: no gear shown. */
    private static final int[] IGHEV_AT = slots(0x01, 0x00, 0x09, HEV_RPM, 0x0a, HEV_PEDAL, 0x0b, HEV_COOLANT, 0x15, GW_ODO, 0x16, GW_SPEED, 0x17, HEV_RANGE, 0x1f, ABS_LAMP, 0x20, HEV_LEVER);

    static final CarModel PD = new CarModel("pd_kr", "i30 PD", FULL, null, true, null);
    // the 1.6 GDi 6AT is the common trim (NA)
    static final CarModel AD = new CarModel("ad_kr", "아반떼 AD", TRIAL, VehicleProfile.Trans.AT, false, null);

    static final CarModel JS = new CarModel("js_kr", "벨로스터 JS", TRIAL, null, true, js());
    /** 쏘나타 뉴 라이즈 (LF facelift, 2017 on; owner 12-25): taken for the common 2.0 6AT until recognised. The hybrids are other products: RECORD. */
    static final CarModel LF = new CarModel("lffl_kr", "쏘나타 뉴 라이즈", TRIAL, VehicleProfile.Trans.AT, false, LF_AT);
    /** 아반떼 AD 후기형 (더 뉴 아반떼, 2018.9 on; owner 12-25): taken for the common 1.6 with the IVT until recognised, so no gear number yet. */
    static final CarModel ADPE = new CarModel("adpe_kr", "아반떼 AD 후기형", TRIAL, VehicleProfile.Trans.IVT, false, ADPE_AT);
    /** 그랜저 IG before the facelift (2016.11 ~ 2019.10; owner 12-25): 6 or 8 gears, no turbo but the diesel's. The hybrid is another product: IGH. */
    static final CarModel IG = new CarModel("ig_kr", "그랜저 IG", TRIAL, VehicleProfile.Trans.AT, false, IG_AT);

    /** 코나 (owner 12-28): two products, the same car and table. 1.6 turbo or 1.6 diesel, both with the 7DCT. The EV is another product: RECORD. */
    static final CarModel OS = new CarModel("os_kr", "코나", TRIAL, VehicleProfile.Trans.DCT, false, IG_AT);
    static final CarModel OS19 = new CarModel("os19_kr", "코나", TRIAL, VehicleProfile.Trans.DCT, false, IG_AT);
    /** 투싼 TL 후기형 (2018.8 ~ 2020.9; owner 12-28): the 7DCT but for the 2.0 diesel's 8AT. */
    static final CarModel TL = new CarModel("tlfl_kr", "투싼 TL 후기형", TRIAL, VehicleProfile.Trans.DCT, false, ADPE_AT);
    /** 베뉴 (2019.7 on; owner 12-28): the 1.6 with the IVT until recognised. */
    static final CarModel QX = new CarModel("qx_kr", "베뉴", TRIAL, VehicleProfile.Trans.IVT, false, ADPE_AT);
    /** 싼타페 TM before the facelift (2018.2 ~ 2020.6; owner 12-28): always 8 gears. */
    static final CarModel TM = new CarModel("tm_kr", "싼타페 TM", TRIAL, VehicleProfile.Trans.AT, false, ADPE_AT);
    /** 그랜저 IG 후기형 (더 뉴 그랜저, 2019.11 ~ 2022; owner 12-28): 2.5, 3.3 or 3.0 LPi, no diesel. The hybrid is another product: IGH19. */
    static final CarModel IG19 = new CarModel("ig19_kr", "그랜저 IG 후기형", TRIAL, VehicleProfile.Trans.AT, false, IG19_AT);
    /** i40, two products of one car (saloon and wagon): 2.0 with the 6AT, 1.7 diesel with the 7DCT. */
    static final CarModel VF = new CarModel("vf_kr", "i40", TRIAL, VehicleProfile.Trans.AT, false, VF_AT);
    static final CarModel VFSD = new CarModel("vfsd_kr", "i40", TRIAL, VehicleProfile.Trans.AT, false, VF_AT);
    /** 맥스크루즈: the Blue Link unit only sends hscan; the standard one is the same product and shows "—" throughout (silent). */
    static final CarModel NC = new CarModel("nc18_kr", "맥스크루즈", TRIAL, VehicleProfile.Trans.AT, false, NC_AT);
    static final CarModel LFH = new CarModel("lfflhev_kr", "쏘나타 HEV", TRIAL, VehicleProfile.Trans.AT, false, LFHEV_AT);
    static final CarModel LFP = new CarModel("lfflphev_kr", "쏘나타 PHEV", TRIAL, VehicleProfile.Trans.AT, false, LFHEV_AT);
    static final CarModel AEH = new CarModel("aehev_kr", "아이오닉 HEV", TRIAL, VehicleProfile.Trans.DCT, false, AEHEV_AT);
    static final CarModel AEP = new CarModel("aephev_kr", "아이오닉 PHEV", TRIAL, VehicleProfile.Trans.DCT, false, AEPHEV_AT);
    /** 그랜저 IG 하이브리드 (2017.3 ~ 2019.10) and 후기형 하이브리드 (2019.11 ~ 2022): the same 2.4 with the 6AT and the same table. */
    static final CarModel IGH = new CarModel("ighev_kr", "그랜저 IG HEV", TRIAL, VehicleProfile.Trans.AT, false, IGHEV_AT);
    static final CarModel IGH19 = new CarModel("ighev19_kr", "그랜저 IG 후기형 HEV", TRIAL, VehicleProfile.Trans.AT, false, IGHEV_AT);
    private static final CarModel[] CARS = {PD, AD, JS, LF, ADPE, IG, OS, OS19, TL, QX, TM, IG19, VF, VFSD, NC, LFH, LFP, AEH, AEP, IGH, IGH19};

    public static CarModel of(String product) {
        for (CarModel c : CARS) if (c.product.equals(product)) return c;
        String p = String.valueOf(product), n = known(p);
        return new CarModel(p, n.isEmpty() ? p : n, RECORD, null, true, null);
    }

    private static volatile CarModel now = PD;   // host tests and the phone: the PD
    public static CarModel current() { return now; }
    /** The app sets it from Build.PRODUCT before reading any value (VehicleDash.loadFloat, HscanDataClient.start). */
    public static void use(String product) { product = product(product); if (!now.product.equals(product)) now = of(product); }

    /** TEST `car js_kr` (docs/TEST_SHORTCUTS.md): a bench unit shows itself as this product; memory only, null = its own. */
    public static volatile String bench;
    /** Build.PRODUCT, or the car a bench unit stands in for. */
    public static String product(String build) { return bench != null ? bench : build; }

    /** This car's hscan slot as the PD's number (what the decoder and Telemetry know), -1 = not on the PD. */
    public int slot(int function) { return at == null ? function : function >= 0 && function < at.length ? at[function] : -1; }
    /** The length this car sends the PD's slot at, where another: the Santa Fe TM's SAS11 has 6 bytes (the PD's 5 come first). The LF's ESP12 has 7 bytes (no counter byte) and its EMS20 3 (the
     *  fuel is in the first two). Its TPMS11 has 2, the lamps only: no pressures, dropped. A longer frame is cut to the PD's length. */
    public int size(int slot, int pd) {
        if (old() && slot == 0x14) return 6;   // FATC1
        if (slot == ABS_LAMP) return old() ? 8 : 4;
        if (hybrid() && slot == GW_SPEED) return 3;
        return this == LF && slot == 0x13 ? 7 : this == LF && slot == 0x21 ? 3 : this == TM && slot == 0x19 ? 6 : pd;
    }
    /** The same for the table check in the diagnostic log (HscanFrameDecoder.table): with the message that is dropped for its length. */
    public int sent(int slot, int pd) { return this == LF && slot == 0x20 ? 2 : size(slot, pd); }

    /** BAT11 (slot 0x00) is read as on the PD: checked there; the other 시험 cars list the same message there (the IG's stock
     *  parser reads its charge and fault bits; Telemetry.battery takes no frame that does not make sense whole). */
    public boolean battery() { return mode == FULL || mode == TRIAL && this != AD; }
    /** The 1B messages (i40, Maxcruz). */
    boolean old() { return this == VF || this == VFSD || this == NC; }
    /** The engine rests while the car drives: 0 rpm is not the engine switched off (MaintLog). */
    public boolean hybrid() { return this == LFH || this == LFP || this == AEH || this == AEP || this == IGH || this == IGH19; }
    /** 스마트 크루즈 작동 · 차로 인식 (CruiseLane, owner 12-29) are read: the PD only, no other car's frames were ever looked at. */
    public boolean cruiseLane() { return SettingsLayout.CRUISE_LANE && this == PD; }
    /** What was proven on the PD only goes out: requests to the car's units (trouble codes; not ECU 번호: ids) and a new navigation patch. Not on the
     *  시험 cars (owner 12-25: wrong values are allowed, unproven commands are not); the live OBD poller asks for pd_kr itself. */
    public boolean asks() { return this == PD; }
    /** ECU 번호 alone (owner 12-29, after it was read in a PD): the 시험 cars too, two standard reads (09, 22) and only when pressed. Their
     *  engine and transmission have the PD's numbers: the stock diagnosis (V141 hyundaiA ~ G, the same bytes) takes MicomProtocolDefault,
     *  EMS 0x27 = 7E0 and TCU 0x26 = 7E1, whatever the car (docs/OTHER_CARS_ko.md). Not a 기록만 car nor a hybrid: their units are others. */
    public boolean ids() { return mode != RECORD && !hybrid(); }
    /** Boost is shown. The PD: always. Another car: once CarSense leaves petrol turbos only (a car without rows in CarSpec: the table's). */
    public boolean turbo() { return this == PD || this != now || CarSpec.rows(product).length == 0 ? turbo : CarSense.turbo(); }
    /** The i30 PD's own gear tables hold as they are (GearRpm, 225/40 R18): the PD, and a manual 1.6 T-GDi JS or AD Sport, early or facelift (the same
     *  M6CF3 and tyre; the JS manual is sold with that engine only). Any other: its table is told from the gears it has driven. */
    public boolean pdGears(VehicleProfile.Trans t) {
        if (this == PD || this == JS && t == VehicleProfile.Trans.MT) return true;
        if (this != AD && this != ADPE || t != VehicleProfile.Trans.MT) return false;
        CarSpec s = CarSpec.current(); return s != null && s.trans == t && s.box == GearRpm.M6CF3;
    }
    /** Root commands may run at all. The AD too: a navigation patch put on before v1.36.2 is still taken off there (원래대로). */
    public boolean roots() { return this == PD || this == AD; }

    /** This car has a 3D model of its own (car3d.CarKind). Every other car shows no car model at all, never another car's (owner
     *  12-25): 내 차 is not among its screens (ClusterPicker.missing, the phone's Pages.fit), 네온 드라이브 is the road alone. A new
     *  model: its mesh and row in CarKind, then its product here. */
    public boolean model3d() { return this == PD || this == JS || "jsn_kr".equals(product); }
    /** The pictures of an i30 (네온 드라이브) are this car's. */
    public boolean i30() { return this == PD; }
    /** That model is not in the app: a download of its own (ModelPack, owner 2026-12-28; CC BY-NC-SA). */
    public boolean pack3d() { return this != PD && model3d(); }

    /** Cars whose unit without Blue Link (ro.product.device "daudiopluslow_...") is sent no car values at all: the raw-copy table of CAN messages
     *  (0x8BC7, 264 bytes) every value here comes from is not in its micom's software. Read out of the official V141 micom files 2026-12-31; the
     *  units without Blue Link of the i30 PD, AD, i40 and LF have the same table as those with it (docs/OTHER_CARS_ko.md). */
    private static final String[] NO_TABLE = {"ig_kr", "ig19_kr", "ighev_kr", "os_kr", "os19_kr", "nc18_kr"};
    public static boolean silent(String product, String device) {
        if (device == null || !device.startsWith("daudiopluslow")) return false;
        for (String p : NO_TABLE) if (p.equals(product)) return true;
        return false;
    }

    /** hscan values are read and shown (FULL, TRIAL). */
    public boolean decodes() { return mode != RECORD; }
    /** For logs and 진단: "pd_kr full". */
    public String tag() { return product + (mode == FULL ? " full" : mode == TRIAL ? " trial" : " record"); }
}
