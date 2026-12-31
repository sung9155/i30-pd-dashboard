import com.veloster.carplayhub.usb.UsbBundle;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;

/** USB 업데이트: only a manifest signed with the update key, in the exact format, for this head unit, is accepted. */
public class UsbBundleTest {
    static void check(boolean v, String message) { if (!v) throw new AssertionError(message); }
    static final String SIGNER = "ab".repeat(32), D = "cd".repeat(32), H = "ef".repeat(32);

    static byte[] sign(PrivateKey k, byte[] data) throws Exception { Signature s = Signature.getInstance("SHA256withRSA"); s.initSign(k); s.update(data); return s.sign(); }
    static byte[] text(String... lines) { return (String.join("\n", lines) + "\n").getBytes(StandardCharsets.US_ASCII); }
    static byte[] good(String... apps) {
        String[] head = {"I30USB1", "release=v1.20.3", "product=pd_kr", "sdk=17", "signer=" + SIGNER};
        String[] all = new String[head.length + apps.length]; System.arraycopy(head, 0, all, 0, head.length); System.arraycopy(apps, 0, all, head.length, apps.length);
        return text(all);
    }
    static String rejected(KeyPair kp, byte[] data) {
        try { UsbBundle.verify(data, sign(kp.getPrivate(), data), kp.getPublic()); return null; } catch (Exception e) { return e.getMessage(); }
    }

    /** A test build's name does not say which cars it knows: on a 시험 car its dashboard needs assets/cars/<product> inside. */
    static void buildHasTheCar(UsbBundle test, UsbBundle release) throws Exception {
        for (String in : new String[] {"", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
            java.io.File f = java.io.File.createTempFile("dash", ".apk");
            java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(f));
            z.putNextEntry(new java.util.zip.ZipEntry("classes.dex")); if (!in.isEmpty()) z.putNextEntry(new java.util.zip.ZipEntry("assets/cars/" + in)); z.close();
            for (String car : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
                test.checkDevice(car, 17); String no = null;
                try { test.checkCar(f, test.apps.get(0)); } catch (java.io.IOException e) { no = e.getMessage(); }
                check(car.equals("pd_kr") || car.equals(in) ? no == null : UsbBundle.NO_TABLE.equals(no), "a test build with [" + in + "] on " + car + ": " + no);
                test.checkCar(f, test.apps.get(1));   // My Apps: no table in it
            }
            // the LF, the AD facelift and the IG: a release is judged by the same file, so one before its table is refused and the first with it goes on
            for (String car : new String[] {"lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
                release.checkDevice(car, 17); String no = null;
                try { release.checkCar(f, release.apps.get(0)); } catch (java.io.IOException e) { no = e.getMessage(); }
                check(in.equals(car) ? no == null : UsbBundle.NO_TABLE.equals(no), "a release with [" + in + "] on " + car + ": " + no);
            }
            release.checkDevice("pd_kr", 17); release.checkCar(f, release.apps.get(0));   // the PD: nothing asked
            f.delete();
        }
        for (String car : new String[] {"ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) check(new java.io.File("apps/dashboard/assets/cars/" + car).isFile(), "this build carries " + car);
        String hub = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/hub/src/com/veloster/carplayhub/usb/UsbBundle.java")), "UTF-8");
        check(hub.contains("checkCar(file, app);"), "checkApk, the way of both USB and phone, looks");
    }

    /** 저장 공간 부족 (12-26): said as that, and a copy cut short leaves no piece. */
    static void fullDisk() throws Exception {
        java.io.File in = java.io.File.createTempFile("stick", ".apk"), out = new java.io.File(in.getPath() + ".copy");
        java.nio.file.Files.write(in.toPath(), new byte[200000]);
        UsbBundle.copy(in, out, 200000, null); check(out.length() == 200000, "a whole copy stays");
        String full = "write failed: ENOSPC (No space left on device)";
        try { UsbBundle.copy(in, out, 200000, n -> { if (n > 100000) throw new java.io.IOException(full); }); check(false, "the full disk is told"); }
        catch (java.io.IOException e) { check(e.getMessage().equals(full) && !out.exists(), "a full disk: no piece left"); }
        try { UsbBundle.copy(in, out, 1000, null); check(false, "longer than the manifest says"); } catch (java.io.IOException e) { check(!out.exists(), "too long: no piece left"); }
        in.delete();
        check(UsbBundle.noSpace(full) && UsbBundle.noSpace("install of com.veloster.dashboard failed: code -4"), "both are 저장 공간 부족");
        check(!UsbBundle.noSpace("install of com.veloster.dashboard failed: code -40") && !UsbBundle.noSpace("USB update rejected: APK sha256") && !UsbBundle.noSpace(null), "other reasons are not");
        String src = "apps/hub/src/com/veloster/carplayhub/";
        String inst = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(src + "usb/UsbInstaller.java")), "UTF-8"), act = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(src + "UsbUpdateActivity.java")), "UTF-8");
        check(inst.contains("UsbBundle.copy(source, out,") && act.contains("if (UsbBundle.noSpace(error)) return t(\"저장 공간 부족"), "the installer and its screen use them");
    }

    public static void main(String[] args) throws Exception {
        fullDisk();
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        KeyPair kp = g.generateKeyPair(), other = g.generateKeyPair();
        String dash = "app=com.veloster.dashboard,6,20000000," + D + ",dashboard.apk,v1.20.3", hub = "app=com.veloster.carplayhub,20,90000," + H + ",hub.apk,1.19";
        byte[] m = good(hub, dash);
        UsbBundle b = UsbBundle.verify(m, sign(kp.getPrivate(), m), kp.getPublic());
        check(b.release.equals("v1.20.3") && b.signer.equals(SIGNER) && b.apps.size() == 2, "a good manifest reads");
        check(b.apps.get(0).packageName.equals(UsbBundle.DASHBOARD) && b.apps.get(1).packageName.equals(UsbBundle.HUB), "the dashboard installs first, My Apps (the installer itself) last");
        check(b.apps.get(0).version == 6 && b.apps.get(0).bytes == 20000000 && b.apps.get(0).file.equals("dashboard.apk") && b.apps.get(0).name.equals("v1.20.3") && b.apps.get(1).name.equals("1.19"), "app fields");
        b.checkDevice("pd_kr", 17);
        try { b.checkDevice("jsn_kr", 17); check(false, "another head unit (the Veloster N) refused"); } catch (java.io.IOException expected) { }
        try { b.checkDevice("js_kr", 17); check(false, "a release before the JS's table refused"); } catch (java.io.IOException e) { check(UsbBundle.JS_OLD.equals(e.getMessage()), "the JS: says from which version"); }
        for (String v : new String[] {"v1.35.7", "v1.35.8", "v1.36.1", "v1.36.2", "v1.37.0"}) {
            byte[] rm = new String(m, StandardCharsets.US_ASCII).replace("v1.20.3", v).getBytes(StandardCharsets.US_ASCII);
            UsbBundle rb = UsbBundle.verify(rm, sign(kp.getPrivate(), rm), kp.getPublic()); boolean went = true;
            rb.checkDevice("pd_kr", 17); try { rb.checkDevice("js_kr", 17); } catch (java.io.IOException old) { went = false; }
            check(went == v.compareTo("v1.36.2") >= 0, "the JS takes " + v + ": " + went);
            String no = null; try { rb.checkDevice("ad_kr", 17); } catch (java.io.IOException old) { no = old.getMessage(); }
            check(v.equals("v1.35.7") ? UsbBundle.AD_OLD.equals(no) : no == null, "the AD takes " + v + ": " + no);
            rb.checkDevice("lffl_kr", 17);   // the LF: its table decides, not the number (buildHasTheCar)
        }
        try { b.checkDevice("ad_kr", 17); check(false, "a release before the AD's table refused"); } catch (java.io.IOException e) { check(UsbBundle.AD_OLD.equals(e.getMessage()), "the AD: says from which version"); }
        byte[] tm = new String(m, StandardCharsets.US_ASCII).replace("v1.20.3", "test-1225a").getBytes(StandardCharsets.US_ASCII);
        UsbBundle tb = UsbBundle.verify(tm, sign(kp.getPrivate(), tm), kp.getPublic());
        tb.checkDevice("pd_kr", 17); tb.checkDevice("js_kr", 17); tb.checkDevice("lffl_kr", 17); tb.checkDevice("ad_kr", 17); tb.checkDevice("adpe_kr", 17); tb.checkDevice("ig_kr", 17); for (String p : new String[] {"os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) { tb.checkDevice(p, 17); check(UsbBundle.benchRefuse("test-1225a", p) != null, "no bench mode on " + p); }   // a test bundle: the PD, the JS, the LF, both ADs and the IG
        buildHasTheCar(tb, b);
        for (String p : new String[] {"jsn_kr", "adpe_kr2", "adpehev_kr", "lfflhev_kr2", "aeev_kr", "ighev_kr2", "ighev19", "ig19_kr2", "ig_kr2", "ig", "osev_kr", "os_kr2", "nc18_kr2", "vf"}) try { tb.checkDevice(p, 17); check(false, p + ": refused as before"); } catch (java.io.IOException expected) { }
        for (String p : new String[] {"js_kr", "ad_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) try { tb.checkDevice(p, 19); check(false, p + ", another API refused"); } catch (java.io.IOException expected) { }
        check(UsbBundle.benchRefuse("test-1225a", "js_kr") != null, "no bench mode on a JS"); check(UsbBundle.benchRefuse("test-1225a", "lffl_kr") != null, "nor on an LF"); check(UsbBundle.benchRefuse("test-1225a", "adpe_kr") != null, "nor on an AD facelift"); check(UsbBundle.benchRefuse("test-1225a", "ig_kr") != null, "nor on an IG");
        try { b.checkDevice("pd_kr", 19); check(false, "another API refused"); } catch (java.io.IOException expected) { }
        // 시험 창구 (btup bench): test builds on a bench unit only
        check(UsbBundle.benchRefuse("test-1219-52cf0279", "trek2") == null, "bench: a test build on a bench unit");
        check(UsbBundle.benchRefuse("1.5-i18n", "sdk_phone") == null, "bench: a local build");
        check(UsbBundle.benchRefuse("v1.34.5", "trek2") != null && UsbBundle.benchRefuse("1.34.5", "trek2") != null, "bench: never a release");
        check(UsbBundle.benchRefuse("test-1219-52cf0279", "pd_kr") != null, "bench: never the head unit");
        check(UsbBundle.benchRefuse(null, "trek2") != null, "bench: unknown name refused");
        // the car a bench unit stands in for (debug.i30pd.car): the same rules, whatever the property says
        check("ig_kr".equals(UsbBundle.benchCar("test-1226a", "trek2", "ig_kr")), "bench car: a test build on a bench unit");
        check(UsbBundle.benchCar("v1.39.0", "trek2", "pd_kr") == null && UsbBundle.benchCar("1.39.0", "trek2", "pd_kr") == null, "bench car: never a release");
        for (String p : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) check(UsbBundle.benchCar("test-1226a", p, "pd_kr") == null, "bench car: never on a head unit");
        check(UsbBundle.benchCar("test-1226a", "trek2", "") == null && UsbBundle.benchCar("test-1226a", "trek2", null) == null && UsbBundle.benchCar(null, "trek2", "pd_kr") == null, "bench car: nothing said");
        for (String f : new String[] {"shared/src/com/veloster/vehicle/BtInstall.java", "shared/src/com/veloster/vehicle/VehicleDash.java"}) {   // the only two that set it, both behind the refusal
            String t = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), "UTF-8");
            int at = t.indexOf("CarModel.bench="); check(at > 0 && t.indexOf("CarModel.bench=", at + 15) < 0 && t.substring(Math.max(0, at - 700), at + 60).contains("UsbBundle.bench"), "bench car: set behind benchRefuse, " + f);
        }
        String inst = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("apps/hub/src/com/veloster/carplayhub/usb/UsbInstaller.java")), "UTF-8");
        check(inst.contains("if (!bench) b.checkDevice(") && inst.contains("UsbBundle.require(bench,"), "bench: UsbInstaller skips the head unit check only under bench");
        // the i30 PD build keeps versionCode between releases: the build name decides
        UsbBundle.App d = b.apps.get(0), h = b.apps.get(1);
        check(UsbBundle.newer(d, 6, "v1.20.2") && UsbBundle.newer(d, 6, "v1.9.9") && !UsbBundle.newer(d, 6, "v1.20.3") && !UsbBundle.newer(d, 6, "v1.20.4") && !UsbBundle.newer(d, 6, "v1.21.0"), "the same versionCode: only a later release");
        check(UsbBundle.newer(d, 6, "test-1128-abc1234") && UsbBundle.newer(d, 6, "1.5-i18n") && UsbBundle.newer(d, 6, null), "over a test build: offered");
        check(UsbBundle.newer(d, 5, "v1.30.0") && !UsbBundle.newer(d, 7, "v1.0.0") && !UsbBundle.newer(d, 0, null), "a higher versionCode wins, a lower one and not installed are refused");
        check(UsbBundle.newer(h, 19, "1.18") && !UsbBundle.newer(h, 20, "1.19"), "My Apps by its versionCode");
        // the signature
        try { UsbBundle.verify(m, sign(other.getPrivate(), m), kp.getPublic()); check(false, "another key refused"); } catch (java.io.IOException e) { check(e.getMessage().contains("signature"), e.getMessage()); }
        byte[] changed = m.clone(); changed[20] ^= 1;
        try { UsbBundle.verify(changed, sign(kp.getPrivate(), m), kp.getPublic()); check(false, "a changed manifest refused"); } catch (java.io.IOException expected) { }
        try { UsbBundle.verify(m, new byte[255], kp.getPublic()); check(false, "short signature refused"); } catch (java.io.IOException expected) { }
        // the format (signed, but wrong)
        check(rejected(kp, good(dash)) == null, "one app alone is fine");
        check(rejected(kp, good()) != null, "no app refused");
        check(rejected(kp, good(dash, dash)) != null, "the same app twice refused");
        check(rejected(kp, good("app=com.evil.app,1,10," + D + ",x.apk,v1.0.0")) != null, "another package refused");
        check(rejected(kp, good("app=com.veloster.dashboard,6,10," + D + ",../x.apk,v1.20.3")) != null, "a path in the file name refused");
        check(rejected(kp, good("app=com.veloster.dashboard,6,99999999," + D + ",d.apk,v1.20.3")) != null, "an oversized APK refused");
        check(rejected(kp, good("app=com.veloster.dashboard,06,10," + D + ",d.apk,v1.20.3")) != null, "a padded number refused");
        check(rejected(kp, good("app=com.veloster.dashboard,6,10," + D + ",d.apk")) != null, "an app line without its version name (upstream's format) refused");
        check(rejected(kp, good("app=com.veloster.dashboard,6,10," + D + ",d.apk,v1 20")) != null, "a version name with a space refused");
        check(rejected(kp, text("VNUSB1", "release=v1.20.3", "product=pd_kr", "sdk=17", "signer=" + SIGNER, dash)) != null, "upstream's format name refused");
        check(rejected(kp, text("I30USB1", "product=pd_kr", "release=v1.20.3", "sdk=17", "signer=" + SIGNER, dash)) != null, "fields out of order refused");
        byte[] crlf = new String(good(dash), StandardCharsets.US_ASCII).replace("\n", "\r\n").getBytes(StandardCharsets.US_ASCII);
        check(rejected(kp, crlf) != null, "CR LF refused");
        System.out.println("PASS: USB update manifest - signature, format, order, device and version checks");
    }
}
