package com.veloster.carplayhub.usb;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * The USB update bundle: a folder i30-update/ on a USB stick with manifest.txt, manifest.sig and the APKs it names.
 * From upstream bcc6141 (Veloster N), with this build's own update key, head unit (pd_kr) and version rule.
 * No Android: host-tested. The Android side (UsbUpdateActivity) copies each APK into the app's own storage, checks it
 * here, then installs it.
 *
 * Why a signature of our own: both apps are signed with the AOSP platform test key, which the head unit accepts and
 * which anyone can download. An APK signed with it proves nothing, so a stick is trusted only when manifest.txt is
 * signed with the update key (RSA 2048, SHA-256; UsbUpdateKey holds the public half) and every APK matches the
 * manifest's size, SHA-256 and signer.
 *
 * manifest.txt (ASCII, LF, this order):
 *   I30USB1
 *   release=v1.20.3                                    (the dashboard build's name; shown, not compared)
 *   product=pd_kr
 *   sdk=17
 *   signer=<SHA-256 of the APK signing certificate, hex>
 *   app=<package>,<versionCode>,<bytes>,<sha256>,<file name>,<versionName>      (one or two: the dashboard and / or My Apps)
 *
 * versionName is in the manifest because this build keeps versionCode fixed between releases and names each build
 * instead (scripts/build.py --version-name): see newer().
 */
public final class UsbBundle {
    public static final String DASHBOARD = "com.veloster.dashboard", HUB = "com.veloster.carplayhub";
    public static final String FOLDER = "i30-update", MANIFEST = "manifest.txt", SIGNATURE = "manifest.sig";
    /** A build name: v1.20.3, test-1128-abc1234, 1.19. */
    static final String NAME = "[A-Za-z0-9][A-Za-z0-9._-]{0,39}";
    public static final int MAX_MANIFEST = 2048, MAX_APK = 64 * 1024 * 1024;
    static final long MAX_EXPANDED = 256L * 1024 * 1024;

    public static final class App {
        public final String packageName, sha256, file, name;
        public final int version, bytes;
        App(String packageName, int version, int bytes, String sha256, String file, String name) {
            this.packageName = packageName; this.version = version; this.bytes = bytes; this.sha256 = sha256; this.file = file; this.name = name;
        }
    }

    public final String release, product, signer;
    public final int sdk;
    /** In install order: the dashboard before My Apps (installing My Apps ends the process doing the install). */
    public final List<App> apps;

    private UsbBundle(String release, String product, int sdk, String signer, List<App> apps) {
        this.release = release; this.product = product; this.sdk = sdk; this.signer = signer; this.apps = apps;
    }

    public static void require(boolean ok, String reason) throws IOException { if (!ok) throw new IOException("USB update rejected: " + reason); }

    /** The signed manifest, or an IOException naming why not. */
    public static UsbBundle verify(byte[] data, byte[] signature, PublicKey key) throws IOException, GeneralSecurityException {
        require(data != null && data.length > 0 && data.length <= MAX_MANIFEST, "manifest size");
        require(signature != null && signature.length == 256, "signature size");
        Signature v = Signature.getInstance("SHA256withRSA"); v.initVerify(key); v.update(data);
        require(v.verify(signature), "signature");
        for (byte b : data) require(b == 10 || (b >= 32 && b <= 126), "ASCII manifest");
        String[] lines = new String(data, "US-ASCII").split("\n", -1);
        require(lines.length >= 7 && lines.length <= 8 && lines[lines.length - 1].length() == 0 && "I30USB1".equals(lines[0]), "format");
        String release = field(lines[1], "release"), product = field(lines[2], "product"), sdk = field(lines[3], "sdk"), signer = field(lines[4], "signer");
        require(release.matches(NAME), "release");
        require(product.matches("[a-z0-9_]{1,32}"), "product");
        require(signer.matches("[0-9a-f]{64}"), "signer");
        List<App> apps = new ArrayList<App>();
        Set<String> seen = new HashSet<String>();
        for (int i = 5; i < lines.length - 1; i++) {
            String[] f = field(lines[i], "app").split(",", -1);
            require(f.length == 6, "app fields");
            require(DASHBOARD.equals(f[0]) || HUB.equals(f[0]), "package");
            require(seen.add(f[0]), "package twice");
            int bytes = number(f[2]);
            require(bytes <= MAX_APK, "APK size");
            require(f[3].matches("[0-9a-f]{64}"), "APK digest");
            require(f[4].matches("[a-z0-9][a-z0-9.-]{0,40}\\.apk"), "APK file name");
            require(f[5].matches(NAME), "version name");
            apps.add(new App(f[0], number(f[1]), bytes, f[3], f[4], f[5]));
        }
        require(!apps.isEmpty(), "no app");
        if (apps.size() == 2 && HUB.equals(apps.get(0).packageName)) apps = Arrays.asList(apps.get(1), apps.get(0));
        return new UsbBundle(release, product, number(sdk), signer, apps);
    }

    private static String field(String line, String name) throws IOException {
        require(line.startsWith(name + "="), "field " + name);
        return line.substring(name.length() + 1);
    }

    private static int number(String s) throws IOException {
        require(s.matches("[1-9][0-9]{0,8}"), "number");
        return Integer.parseInt(s);
    }

    /** The bundle is for this head unit. The PD's bundle goes on CarModel's 시험 cars too (owner 12-25): releases from
     *  AD_FIRST on an AD, from JS_FIRST on a Veloster JS, on every other one (TABLED)
     *  any dashboard with its table in it: older ones have no signal table for it. */
    public void checkDevice(String liveProduct, int liveSdk) throws IOException {
        needs = null;
        if (("ad_kr".equals(liveProduct) || "js_kr".equals(liveProduct)) && release(release) < 0 || tabled(liveProduct)) needs = "assets/cars/" + liveProduct;   // a test build's name does not say it: checkApk looks
        if ("ad_kr".equals(liveProduct) && "pd_kr".equals(product) && sdk == liveSdk) {   // 아반떼 AD (owner 12-25): its table is in from AD_FIRST on
            if (release(release) >= 0 && release(release) < release(AD_FIRST)) throw new IOException(AD_OLD);
            return;
        }
        if ("js_kr".equals(liveProduct) && "pd_kr".equals(product) && sdk == liveSdk) {
            if (release(release) >= 0 && release(release) < release(JS_FIRST)) throw new IOException(JS_OLD);
            return;
        }
        if (tabled(liveProduct) && "pd_kr".equals(product) && sdk == liveSdk) return;   // no version number: checkApk looks for its table in every build
        require(product.equals(liveProduct) && sdk == liveSdk, "made for " + product + " / API " + sdk);
    }

    /** The 시험 cars after the AD and the JS (CarModel, owner 12-25 and 12-28): 쏘나타 뉴 라이즈, 아반떼 AD 후기형, 그랜저 IG, 코나 (two products), 투싼 TL 후기형, 베뉴, 싼타페 TM, 그랜저 IG 후기형; owner 12-30: i40 (two products), 맥스크루즈, 쏘나타 뉴 라이즈 and 아이오닉 hybrids; 12-31: the 그랜저 IG hybrids. */
    private static final String[] TABLED = {"lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr",
        "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"};
    private static boolean tabled(String car) { for (String c : TABLED) if (c.equals(car)) return true; return false; }

    public static final String AD_FIRST = "v1.35.8", JS_FIRST = "v1.36.2";
    /** The dashboard must have this file in it (a 시험 car and a build whose name does not say it), or null. */
    private String needs;
    /** Shown as it is, here and on the phone. */
    public static final String AD_OLD = "아반떼 AD는 v1.35.8부터", NO_TABLE = "이 차를 모르는 옛 버전", JS_OLD = "벨로스터 JS는 v1.36.2부터";

    /** Why the 시험 창구 (BtInstall.bench: skip checkDevice on a bench unit) may not go on, or null: a release build (vX.Y.Z)
     *  or the head unit itself never. */
    public static String benchRefuse(String appName, String product) {
        if (appName == null || release(appName) >= 0) return "release build " + appName;
        if ("pd_kr".equals(product) || "ad_kr".equals(product) || "js_kr".equals(product) || tabled(product)) return "the head unit itself (" + product + ")";   // CarModel's 시험 cars, cars too
        return null;
    }

    /** The car a bench unit stands in for from the process's start (debug.i30pd.car, which only a shell can set; scripts/k88head.py),
     *  or null: benchRefuse's rules, so never a release and never a head unit. */
    public static String benchCar(String appName, String product, String said) {
        return said != null && said.matches("[a-z0-9]+_kr") && benchRefuse(appName, product) == null ? said : null;
    }

    /** An app worth installing over the one installed (versionCode and versionName; 0 = not installed is refused): a higher
     *  versionCode, or the same versionCode under another name. When both names are releases (v1.20.3) only a later one;
     *  a test build on either side is offered either way, the screen shows both names. A lower versionCode never: the
     *  head unit refuses it. (Upstream compares versionCode alone; here it stays the same between releases.) */
    public static boolean newer(App app, int installedVersion, String installedName) {
        if (installedVersion <= 0 || app.version < installedVersion) return false;
        if (app.version > installedVersion) return true;
        if (app.name.equals(installedName)) return false;
        long a = release(app.name), b = release(installedName);
        return a < 0 || b < 0 || a > b;
    }

    /** v1.20.3 (or 1.20.3) as one number; -1 for any other name (a test build). */
    public static long release(String name) {
        if (name == null || !name.matches("v?[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}")) return -1;
        String[] p = (name.startsWith("v") ? name.substring(1) : name).split("\\.");
        return Long.parseLong(p[0]) * 1000000 + Long.parseLong(p[1]) * 1000 + Long.parseLong(p[2]);
    }

    /** A copied APK: the manifest's size and SHA-256, a single signer whose certificate hashes to the manifest's signer
     *  on every entry (V1 JAR signatures, the only kind API 17 knows), a classes.dex and an AndroidManifest.xml. */
    public void checkApk(File file, App app) throws IOException, GeneralSecurityException {
        require(file.length() == app.bytes && sha256(file).equals(app.sha256), "APK changed");
        require(apkSigner(file).equals(signer), "APK signer");
        checkCar(file, app);
    }

    /** After checkDevice: the dashboard has this 시험 car's table (the installers look for the same file). */
    public void checkCar(File file, App app) throws IOException {
        if (needs == null || !DASHBOARD.equals(app.packageName)) return;
        JarFile z = new JarFile(file, false);
        try { if (z.getEntry(needs) == null) throw new IOException(NO_TABLE); } finally { z.close(); }
    }

    /** The SHA-256 of an APK's one signing certificate: every entry outside META-INF signed by it (V1 JAR signatures, the
     *  only kind API 17 knows), within the size limits, with a classes.dex and an AndroidManifest.xml. Also the 폰 → 차
     *  업데이트's file without a manifest (BtInstall), whose signer is then compared with the installed app's. */
    public static String apkSigner(File file) throws IOException, GeneralSecurityException {
        JarFile jar = new JarFile(file, true);
        boolean dex = false, manifest = false; long expanded = 0; Set<String> names = new HashSet<String>(); String found = null;
        try {
            byte[] buffer = new byte[8192];
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement(); String name = e.getName();
                require(names.add(name) && names.size() <= 8192 && !name.startsWith("/") && !name.contains("..") && !name.contains("\\"), "ZIP entry");
                if (e.isDirectory()) continue;
                InputStream in = jar.getInputStream(e);
                try { int n; while ((n = in.read(buffer)) != -1) { expanded += n; require(expanded <= MAX_EXPANDED, "expanded size"); } } finally { in.close(); }
                if (name.startsWith("META-INF/")) continue;
                Certificate[] certs = e.getCertificates();
                require(certs != null && certs.length == 1, "unsigned entry " + name);
                String c = hex(MessageDigest.getInstance("SHA-256").digest(certs[0].getEncoded()));
                require(found == null || found.equals(c), "APK signer");
                found = c;
                if (name.equals("classes.dex")) dex = true;
                if (name.equals("AndroidManifest.xml")) manifest = true;
            }
        } catch (SecurityException e) {
            throw new IOException("USB update rejected: APK signature");
        } finally { jar.close(); }
        require(dex && manifest, "APK structure");
        return found;
    }

    /** Bytes copied so far. */
    public interface Copied { void at(long bytes) throws IOException; }
    /** An APK of max bytes copied to out; cut short (a full disk, the stick pulled out) leaves no piece behind. */
    public static void copy(File source, File out, long max, Copied told) throws IOException {
        boolean whole = false;
        try {
            InputStream in = new FileInputStream(source);
            try {
                OutputStream os = new FileOutputStream(out);
                try {
                    byte[] b = new byte[65536]; int n; long total = 0;
                    while ((n = in.read(b)) != -1) { total += n; require(total <= max, source.getName() + " grew"); os.write(b, 0, n); if (told != null) told.at(total); }
                } finally { os.close(); }
            } finally { in.close(); }
            whole = true;
        } finally { if (!whole) out.delete(); }
    }

    /** The reason of a copy or an install that failed for want of storage: the write's ENOSPC, or the package manager's
     *  INSTALL_FAILED_INSUFFICIENT_STORAGE (-4, UsbInstaller.waitFor). */
    public static boolean noSpace(String error) {
        return error != null && (error.contains("ENOSPC") || error.contains("No space left") || error.endsWith("failed: code -4"));
    }

    public static String sha256(File file) throws IOException, GeneralSecurityException {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = new FileInputStream(file);
        try { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) != -1) md.update(b, 0, n); } finally { in.close(); }
        return hex(md.digest());
    }

    public static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) { int n = b & 255; if (n < 16) s.append('0'); s.append(Integer.toHexString(n)); }
        return s.toString();
    }

    public static byte[] read(File file, int max) throws IOException {
        require(file.isFile() && file.length() <= max, file.getName() + " size");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = new FileInputStream(file);
        try { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) != -1) { out.write(b, 0, n); require(out.size() <= max, file.getName() + " size"); } } finally { in.close(); }
        return out.toByteArray();
    }

    /** An X.509 SubjectPublicKeyInfo (DER, hex) as a key. */
    public static PublicKey key(String derHex) throws GeneralSecurityException {
        byte[] b = new byte[derHex.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(derHex.substring(i * 2, i * 2 + 2), 16);
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(b));
    }
}
