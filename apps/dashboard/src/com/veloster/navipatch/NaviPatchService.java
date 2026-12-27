package com.veloster.navipatch;

import android.app.IntentService;
import android.content.Context;
import android.content.Intent;
import android.os.Environment;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 설정 → 내비 → 내비 패치 설치 / 원래대로, in its own process (:navipatch, large heap: the head unit's framework odex
 * files are read whole). Install: root (the OEM amossu) → back up the navigation's data to the USB-visible storage →
 * NaviPatcher on the head unit's own files → V1 sign with the platform test key the factory navigation carries →
 * `pm install -r` (a system-app update in /data/app; /system stays as it is) → read back. Remove: `pm uninstall`
 * drops only the update, and Android keeps the data (same versionCode).
 * Progress goes to the status file STATUS_FILE (read by the settings pane in the app process) and the STATUS broadcast.
 *
 * i30 PD: V141's package scan at every cold boot (this head unit has no quick boot: every ignition is one) drops an
 * update whose versionCode is not above the system copy's (the menu patch vanished that way, 2026-11-13). The patch
 * therefore carries the factory versionCode + 1 (NaviPatcher.withVersionCode, as the SystemUI and menu patches do) and
 * stays (emulator 2026-11-30: "ignored: updated version 2 better than this 1"). The price: going back to the factory
 * copy is a downgrade, and Android then deletes the navigation's data even with `pm uninstall -k` (emulator) — so
 * 원래대로 backs the data up, uninstalls and puts it back (removeKeepingData).
 * After a cold boot (BootReceiver → scheduleRestore, one alarm, a few minutes in) ACTION_RESTORE checks once: a patch
 * made from other factory files than /system holds now (a firmware update; the old patch would still win the scan) is
 * removed the same way; a patch gone though the factory files are the same (something else removed it) comes back
 * from the kept copy (KEPT). Otherwise nothing: no reinstall, no navigation restart.
 */
public final class NaviPatchService extends IntentService {
    public static final String ACTION_INSTALL = "com.veloster.dashboard.NAVI_PATCH_INSTALL";
    public static final String ACTION_REMOVE = "com.veloster.dashboard.NAVI_PATCH_REMOVE";
    public static final String ACTION_RESTORE = "com.veloster.dashboard.NAVI_PATCH_RESTORE";
    /** After a cold boot: the package scan has settled and the first minutes of driving are not slowed. */
    static final long RESTORE_DELAY_MS = 3 * 60 * 1000;
    static final String KEPT = "navi-osd.apk";
    public static final String ACTION_STATUS = "com.veloster.dashboard.NAVI_PATCH_STATUS";
    public static final String KEY_STEP = "step", KEY_DETAIL = "detail", KEY_BUSY = "busy", KEY_ERROR = "error",
        KEY_PERCENT = "percent";
    /** The progress lines, the Korean UiText keys the settings pane translates. */
    public static final String[] STEPS = {"시작", "루트 권한 확인", "내비 데이터 백업", "순정 내비 고치는 중 (1~2분)", "서명",
        "설치 (내비 잠시 재시작)", "설치 완료", "원래대로 되돌리는 중", "원래대로 되돌림", "설치 실패", "되돌리기 실패"};
    static final String STAGED = "/data/local/tmp/vn-navi-osd.apk";
    static final String ASSETS = "navipatch/";

    public NaviPatchService() { super("navipatch"); }

    private static final String EXTRA_MAP = "map_pace";
    /** mapPace: install with 지도 자주 그리기 (NaviMapPatch). */
    public static void start(Context c, boolean install, boolean mapPace) {
        Intent i = new Intent(c, NaviPatchService.class).putExtra(EXTRA_MAP, mapPace);
        i.setAction(install ? ACTION_INSTALL : ACTION_REMOVE);
        c.startService(i);
    }

    /** BootReceiver, cold boot only: one alarm when a kept patch exists (a file check here, the rest in :navipatch later). */
    public static void scheduleRestore(Context c) {
        if (!new File(c.getFilesDir(), KEPT).isFile()) return;
        Intent i = new Intent(c, NaviPatchService.class).setAction(ACTION_RESTORE);
        android.app.PendingIntent pi = android.app.PendingIntent.getService(c, 0, i, android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        ((android.app.AlarmManager) c.getSystemService(ALARM_SERVICE)).set(android.app.AlarmManager.ELAPSED_REALTIME,
                android.os.SystemClock.elapsedRealtime() + RESTORE_DELAY_MS, pi);
    }

    /**
     * The progress for the settings pane (another process): one small properties file, written whole to a temporary
     * file and renamed over (atomic). MODE_MULTI_PROCESS preferences did not hold: Android 4.2 reloads them in the
     * reader on any change, and a read during the writer's commit finds the file half written or only the writer's
     * .bak, and even renames that .bak back over the new file — an empty map, busy false: the pane showed '설치 안 됨'
     * in the middle of an install (car 2026-11-30, the odex patch running).
     */
    static java.util.Properties status(Context c) {
        java.util.Properties p = new java.util.Properties();
        try {
            InputStream in = new java.io.FileInputStream(new File(c.getFilesDir(), STATUS_FILE));
            try { p.load(in); } finally { in.close(); }
        } catch (IOException ignored) {
            // never installed
        }
        return p;
    }
    static final String STATUS_FILE = "navi_patch.status", KEY_PID = "pid";

    /**
     * busy as written, and the :navipatch process that wrote it still there: a process killed mid-install (low memory:
     * the emulator 2026-11-30) never writes busy=false, and the pane would wait for it for good.
     */
    static boolean died(java.util.Properties p) {
        if (!"true".equals(p.getProperty(KEY_BUSY))) return false;
        String pid = p.getProperty(KEY_PID, "");
        return pid.length() > 0 && !new File("/proc/" + pid + "/cmdline").exists();
    }
    public static boolean busy(Context c) { java.util.Properties p = status(c); return "true".equals(p.getProperty(KEY_BUSY)) && !died(p); }
    public static String step(Context c) { return status(c).getProperty(KEY_STEP, ""); }
    public static String detail(Context c) {
        java.util.Properties p = status(c);
        return died(p) ? "작업 중단됨 · 다시 누르기" : p.getProperty(KEY_DETAIL, "");
    }
    /** 0..100 of the whole install while busy (-1 unknown). */
    public static int percent(Context c) {
        try { return Integer.parseInt(status(c).getProperty(KEY_PERCENT, "-1")); } catch (NumberFormatException e) { return -1; }
    }
    public static boolean failed(Context c) { java.util.Properties p = status(c); return "true".equals(p.getProperty(KEY_ERROR)) || died(p); }

    private volatile int percent = -1;
    private long lastSent;
    private String stepNow = "", detailNow = "";
    private boolean busyNow, errorNow;

    /** The whole status file anew, then the STATUS broadcast. */
    private synchronized void publish() {
        java.util.Properties p = new java.util.Properties();
        p.setProperty(KEY_STEP, stepNow);
        p.setProperty(KEY_DETAIL, detailNow);
        p.setProperty(KEY_BUSY, String.valueOf(busyNow));
        p.setProperty(KEY_ERROR, String.valueOf(errorNow));
        p.setProperty(KEY_PERCENT, String.valueOf(percent));
        p.setProperty(KEY_PID, String.valueOf(android.os.Process.myPid()));
        File f = new File(getFilesDir(), STATUS_FILE), tmp = new File(getFilesDir(), STATUS_FILE + ".tmp");
        try {
            OutputStream o = new FileOutputStream(tmp);
            try { p.store(o, null); } finally { o.close(); }
            if (!tmp.renameTo(f)) android.util.Log.w("NaviPatch", "status rename failed");
        } catch (IOException e) {
            android.util.Log.w("NaviPatch", "status", e);
        }
        Intent i = new Intent(ACTION_STATUS);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    /** The whole install in steps: root 0-2, backup 2-25, patch 25-85, sign 85-90, install 90-100. */
    private void progress(int value) {
        if (value <= percent) return;
        percent = Math.min(100, value);
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastSent < 300 && percent < 100) return;   // the pane redraws a few times a second at most
        lastSent = now;
        publish();
    }

    @Override protected void onHandleIntent(Intent intent) {
        if (intent != null && ACTION_RESTORE.equals(intent.getAction())) {
            try { restore(); } catch (Throwable t) { android.util.Log.w("NaviPatch", "restore failed", t); }
            return;
        }
        boolean install = intent != null && ACTION_INSTALL.equals(intent.getAction());
        percent = 0;
        try {
            report("시작", true, false);
            if (install) install(intent.getBooleanExtra(EXTRA_MAP, false)); else remove();
            report(install ? "설치 완료" : "원래대로 되돌림", false, false);
        } catch (Throwable t) {
            android.util.Log.e("NaviPatch", "failed", t);
            String m = t.getMessage();
            report(install ? "설치 실패" : "되돌리기 실패", m == null ? t.getClass().getSimpleName() : m, false, true);
        }
    }

    /** The PD only (owner 12-25). remove() asks nothing: an AD patched before v1.36.2 goes back to the factory navigation. */
    private static boolean allowed() { return com.veloster.vehicle.CarModel.of(android.os.Build.PRODUCT).asks(); }

    private void install(boolean mapPace) throws Exception {
        if (!allowed()) throw new IOException("시험 차종 · 지원 안 함");
        File apk = new File(NaviPatchStatus.FACTORY_APK), odex = new File(NaviPatchStatus.FACTORY_ODEX);
        if (!apk.isFile() || !odex.isFile()) throw new IOException("순정 내비 파일 없음 · " + NaviPatchStatus.FACTORY_APK);
        report("루트 권한 확인", true, false);
        if (!root("id").contains("uid=0(")) throw new IOException("루트 실행 도구(amossu) 응답 없음");
        progress(2);
        byte[] bridge = asset("bridge.dex"), key = asset("platform.pk8"), cert = asset("platform.x509.pem");
        if (bridge == null || key == null || cert == null) throw new IOException("이 빌드에 내비 패치 파일 없음");
        byte[] pace = mapPace ? asset("pace.dex") : null;
        if (mapPace && pace == null) throw new IOException("이 빌드에 내비 패치 파일 없음");

        report("내비 데이터 백업", true, false);
        File dir = backupDir();
        File backup = new File(dir, "navi-data-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".tgz");
        // what the archive takes in (BACKUP_EXCLUDE left out), uncompressed: the room check, and the progress against
        // about half of it (the car's data compressed 63.7 MB to 27.9 MB)
        long raw = -1;
        try {
            raw = Long.parseLong(root("busybox tar -cf - -C /data/data" + NaviPatcher.excludes(NaviPatchStatus.PACKAGE) + " "
                    + NaviPatchStatus.PACKAGE + " 2>/dev/null | busybox wc -c").trim().split("\\s+")[0]);   // stderr: root() merges it
        } catch (RuntimeException ignored) {}
        if (raw < 0) throw new IOException("내비 데이터 크기 확인 실패");
        long need = raw + ROOM_MARGIN, free = dir.getUsableSpace();
        if (free < need) throw new IOException("저장공간 부족 · 설치 안 함 · " + mb(free) + " MB < " + mb(need) + " MB");   // free < need
        final long estimate = Math.max(1, raw / 2);
        final File archive = backup;
        final boolean[] running = {true};
        Thread watch = new Thread(new Runnable() {
            public void run() {
                while (running[0]) {
                    progress(2 + (int) Math.min(22, 22 * archive.length() / estimate));
                    try { Thread.sleep(500); } catch (InterruptedException e) { return; }
                }
            }
        });
        watch.start();
        String out;
        try {
            out = root(NaviPatcher.backupCommand(NaviPatchStatus.PACKAGE, backup.getPath()) + " && echo VN_OK");
        } finally {
            running[0] = false;
            watch.interrupt();
        }
        if (!out.contains("VN_OK") || backup.length() < 64) throw new IOException("내비 데이터 백업 실패 · 설치 안 함");
        pruneBackups(dir, backup.getName());
        progress(25);

        String apkSha = NaviPatchStatus.sha256(apk), odexSha = NaviPatchStatus.sha256(odex), bridgeSha = NaviPatchStatus.sha256(bridge), paceSha = pace == null ? null : NaviPatchStatus.sha256(pace);
        File reuse = reusable(apkSha, odexSha, bridgeSha, paceSha);
        if (reuse != null) {   // made before from exactly these files (원래대로 keeps it as SPARE): no odex patch again (1.5 min on the car)
            android.util.Log.i("NaviPatch", "install: reusing " + reuse.getName());
            File kept = new File(getFilesDir(), KEPT);
            if (!reuse.equals(kept) && !reuse.renameTo(kept)) throw new IOException("보관본 이동 실패");
            installSigned(kept);
            return;
        }

        report("순정 내비 고치는 중 (1~2분)", true, false);
        byte[] dex = patchInDalvikvm(odex, bridge, pace);
        if (dex == null) {   // the separate VM did not work: the same patch here, slower (see NaviPatchMain)
            android.util.Log.w("NaviPatch", "dalvikvm patch unavailable, patching in this process");
            dex = NaviPatcher.patch(odex, Collections.singletonList("/system/framework"), bridge, pace, new NaviPatcher.Log() {
                public void line(String s) { android.util.Log.i("NaviPatch", s); }
                public void progress(int p) { NaviPatchService.this.progress(25 + 60 * p / 100); }
            }).dex;
        }
        progress(85);

        report("서명", true, false);
        LinkedHashMap<String, ApkV1Signer.Entry> entries = new LinkedHashMap<String, ApkV1Signer.Entry>();
        ZipFile z = new ZipFile(apk);
        try {
            for (Enumeration<? extends ZipEntry> it = z.entries(); it.hasMoreElements(); ) {
                ZipEntry e = it.nextElement();
                if (e.isDirectory() || e.getName().startsWith("META-INF/") || e.getName().equals("classes.dex")) continue;
                entries.put(e.getName(), new ApkV1Signer.Entry(read(z.getInputStream(e)), e.getMethod() == ZipEntry.STORED ? ZipEntry.STORED : ZipEntry.DEFLATED));
            }
        } finally {
            z.close();
        }
        entries.put("classes.dex", new ApkV1Signer.Entry(dex, ZipEntry.DEFLATED));
        ApkV1Signer.Entry manifest = entries.get("AndroidManifest.xml");   // one above the factory copy: survives the boot scan
        if (manifest == null) throw new IOException("AndroidManifest.xml 없음");
        entries.put("AndroidManifest.xml", new ApkV1Signer.Entry(NaviPatcher.withVersionCode(manifest.data, NaviPatcher.versionCode(manifest.data) + 1), manifest.method));
        String marker = "version=" + NaviPatcher.VERSION + "\nsource_apk_sha256=" + apkSha
                + "\nsource_odex_sha256=" + odexSha + "\nbridge_sha256=" + bridgeSha + "\nmade_by=com.veloster.dashboard\n"
                + NaviPatcher.mapPaceLines(paceSha, pace != null && NaviPatcher.hasMapPace(dex));
        entries.put(NaviPatchStatus.MARKER, new ApkV1Signer.Entry(marker.getBytes("UTF-8"), ZipEntry.DEFLATED));
        PrivateKey pk = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(key));
        X509Certificate x = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(cert));
        File signed = new File(getFilesDir(), KEPT);   // kept for restore()
        OutputStream o = new FileOutputStream(signed);
        try { ApkV1Signer.sign(entries, pk, x, o); } finally { o.close(); }
        installSigned(signed);
    }

    private void installSigned(File signed) throws IOException, InterruptedException {
        progress(90);
        report("설치 (내비 잠시 재시작)", true, false);
        String out = pmInstall(signed);
        if (!out.contains("Success")) { signed.delete(); throw new IOException("pm install: " + tail(out)); }
        NaviPatchStatus s = NaviPatchStatus.read(this);
        if (s.state != NaviPatchStatus.PATCHED) throw new IOException("설치 뒤 확인 실패 · " + s.path);
        progress(100);
    }

    /** Room the install needs on top of the archive: the patch APK three times (kept, staged, /data/app), dalvik-cache, slack. */
    static final long ROOM_MARGIN = 20L << 20;
    /** Backups kept in vndashboard/ (install and 원래대로 together): only the newest; older ones go once a new one is
     *  written (upstream 2904562: one backup, the storage is the /data partition). */
    static final int KEEP_BACKUPS = 1;
    /** 원래대로 keeps the patch here (KEPT is what restore() puts back after a cold boot, so not that name). */
    static final String SPARE = "navi-osd-spare.apk";

    private static long mb(long bytes) { return (bytes + (1 << 19)) >> 20; }

    private static File backupDir() throws IOException {
        File dir = new File(Environment.getExternalStorageDirectory(), "vndashboard");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("백업 폴더 생성 실패 · " + dir);
        return dir;
    }

    /** After the new backup just: our older ones beyond KEEP_BACKUPS go (root wrote them). */
    private static void pruneBackups(File dir, String just) {
        for (String n : NaviPatcher.oldBackups(dir.list(), KEEP_BACKUPS, just)) {
            try {
                root("rm -f " + new File(dir, n).getPath());
                android.util.Log.i("NaviPatch", "old backup deleted: " + n);
            } catch (Exception e) {
                android.util.Log.w("NaviPatch", "old backup " + n, e);
            }
        }
    }

    /** KEPT or SPARE when it was made from exactly these factory files with this build's bridge and the map pacing as asked (paceSha); else null. */
    private File reusable(String apkSha, String odexSha, String bridgeSha, String paceSha) {
        for (String name : new String[] {KEPT, SPARE}) {
            File f = new File(getFilesDir(), name);
            if (!f.isFile()) continue;
            java.util.Properties p = NaviPatchStatus.marker(f);
            if (p != null && NaviPatcher.canReuse(p, apkSha, odexSha, bridgeSha, paceSha)) return f;
        }
        return null;
    }

    /**
     * NaviPatchMain in a dalvikvm with roomy heap options (as root through FontManager.root, the one process start),
     * its progress file polled; null when that VM cannot run here.
     */
    private byte[] patchInDalvikvm(File odex, byte[] bridge, byte[] pace) {
        File dir = getCacheDir();
        final File bridgeFile = new File(dir, "navipatch-bridge.dex"), paceFile = new File(dir, "navipatch-pace.dex"), out = new File(dir, "navipatch-out.dex"),
            progressFile = new File(dir, "navipatch-progress");
        out.delete();
        progressFile.delete();
        final boolean[] running = {true};
        Thread watch = null;
        try {
            OutputStream o = new FileOutputStream(bridgeFile);
            try { o.write(bridge); } finally { o.close(); }
            bridgeFile.setReadable(true, false);
            if (pace != null) {
                o = new FileOutputStream(paceFile);
                try { o.write(pace); } finally { o.close(); }
                paceFile.setReadable(true, false);
            }
            dir.setExecutable(true, false);
            watch = new Thread(new Runnable() {
                public void run() {
                    while (running[0]) {
                        try {
                            byte[] b = read(new java.io.FileInputStream(progressFile));
                            progress(25 + 60 * Integer.parseInt(new String(b, "UTF-8").trim()) / 100);
                        } catch (Exception ignored) {
                            // not written yet
                        }
                        try { Thread.sleep(500); } catch (InterruptedException e) { return; }
                    }
                }
            });
            watch.start();
            String result = root("dalvikvm -Xms160m -Xmx256m -XX:HeapMinFree=32m -XX:HeapMaxFree=96m -cp " + getApplicationInfo().sourceDir
                    + " com.veloster.navipatch.NaviPatchMain " + odex.getPath() + " /system/framework " + bridgeFile.getPath()
                    + " " + out.getPath() + " " + progressFile.getPath() + (pace == null ? "" : " " + paceFile.getPath()) + " 2>&1");
            if (!result.contains("VN_PATCH_OK") || !out.isFile()) {
                android.util.Log.w("NaviPatch", "dalvikvm: " + tail(result));
                return null;
            }
            return read(new java.io.FileInputStream(out));
        } catch (Exception e) {
            android.util.Log.w("NaviPatch", "dalvikvm", e);
            return null;
        } finally {
            running[0] = false;
            if (watch != null) watch.interrupt();
            bridgeFile.delete();
            paceFile.delete();
            out.delete();
            progressFile.delete();
        }
    }

    private String pmInstall(File signed) throws IOException, InterruptedException {
        return root("busybox cp " + signed.getPath() + " " + STAGED + " && chmod 644 " + STAGED + " && pm install -r " + STAGED + "; rm " + STAGED);
    }

    /**
     * The kept patch back after the cold-boot scan dropped it: silent (no progress lines), once per alarm. Only when
     * the factory copy runs and the kept patch was made from exactly these factory files; otherwise nothing, and a
     * patch made from other factory files (firmware update) is deleted.
     */
    private void restore() throws Exception {
        File kept = new File(getFilesDir(), KEPT);
        if (!kept.isFile()) return;
        String odexSha = NaviPatchStatus.sha256(new File(NaviPatchStatus.FACTORY_ODEX)), apkSha = NaviPatchStatus.sha256(new File(NaviPatchStatus.FACTORY_APK));
        NaviPatchStatus s = NaviPatchStatus.read(this);
        if (s.path != null && !s.path.startsWith("/system/")) {   // an update runs: ours, made from these factory files?
            java.util.Properties on = NaviPatchStatus.marker(new File(s.path));
            if (on == null || sameFactory(on, odexSha, apkSha)) { android.util.Log.i("NaviPatch", "restore: state " + s.state + ", nothing to do"); return; }
            android.util.Log.w("NaviPatch", "restore: the factory navigation changed under the patch (firmware update): removing it");
            kept.delete();
            removeKeepingData();
            return;
        }
        if (s.state != NaviPatchStatus.NOT_PATCHED) return;
        java.util.Properties p = NaviPatchStatus.marker(kept);
        if (p == null || !sameFactory(p, odexSha, apkSha)) {
            android.util.Log.i("NaviPatch", "restore: the factory navigation changed, the kept patch is stale");
            kept.delete();
            return;
        }
        if (!allowed()) { android.util.Log.i("NaviPatch", "restore: not on this car, the factory navigation stays"); return; }
        String out = pmInstall(kept);   // the safety net: something removed the patch though /system is the same
        android.util.Log.i("NaviPatch", "restore: " + tail(out) + ", state " + NaviPatchStatus.read(this).state);
    }

    static boolean sameFactory(java.util.Properties p, String odexSha, String apkSha) {
        return odexSha.length() > 0 && p.getProperty("source_odex_sha256", "").equals(odexSha) && p.getProperty("source_apk_sha256", "").equals(apkSha);
    }

    /**
     * pm uninstall of the patch with the navigation's data kept: the patch is one versionCode above the factory copy,
     * so the uninstall is a downgrade and Android deletes the data (emulator 2026-11-30, `-k` too). Backs it up first,
     * puts it back owned by the navigation's uid, and keeps the lib link Android just made (the archive's points at the
     * update's path). The archive stays in vndashboard/ (navi-data-before-remove-*.tgz).
     */
    private String removeKeepingData() throws IOException, InterruptedException {
        File dir = backupDir();
        String b = new File(dir, "navi-data-before-remove-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".tgz").getPath();
        String out = root(NaviPatcher.removeScript(NaviPatchStatus.PACKAGE, b));
        android.util.Log.i("NaviPatch", "remove: " + tail(out));
        if (out.contains("VN_NOBACKUP")) throw new IOException("내비 데이터 백업 실패 · 되돌리지 않음");
        pruneBackups(dir, new File(b).getName());
        if (out.contains("VN_CHANGED")) throw new IOException("되돌림 · 백업 파일 변경됨 · 내비 데이터 복원 안 함 · " + b);
        if (!out.contains("VN_RESTORED")) throw new IOException("되돌림 · 내비 데이터 복원 실패 · " + b);
        return out;
    }


    private void remove() throws Exception {
        File kept = new File(getFilesDir(), KEPT), spare = new File(getFilesDir(), SPARE);
        spare.delete();   // 원래대로 also means: no restore after the next cold boot; the patch waits as SPARE for 패치 설치
        if (kept.isFile() && !kept.renameTo(spare)) kept.delete();
        report("원래대로 되돌리는 중", true, false);
        if (!root("id").contains("uid=0(")) throw new IOException("루트 실행 도구(amossu) 응답 없음");
        progress(30);
        String out = removeKeepingData();
        progress(100);
        NaviPatchStatus s = NaviPatchStatus.read(this);
        if (s.state != NaviPatchStatus.NOT_PATCHED) throw new IOException("pm uninstall: " + tail(out));
    }

    private void report(String step, boolean busy, boolean error) { report(step, "", busy, error); }

    private void report(String step, String detail, boolean busy, boolean error) {
        stepNow = step; detailNow = detail; busyNow = busy; errorNow = error;
        publish();
    }

    private byte[] asset(String name) {
        try {
            return read(getAssets().open(ASSETS + name));
        } catch (IOException e) {
            return null;
        }
    }

    /** A shell command as root through the OEM amossu (FontManager.root: the car apps' one place that starts a process). */
    static String root(String command) throws IOException, InterruptedException {
        if (!new File(com.veloster.vehicle.FontManager.AMOSSU).isFile()) throw new IOException("루트 실행 도구(amossu) 없음");
        // amossu is setuid, so the kernel drops LD_LIBRARY_PATH: without it `pm` (app_process) dies with SIGSEGV and
        // busybox tar's gzip writes nothing (both seen on the car, 2026-11-29)
        return com.veloster.vehicle.FontManager.root("-c", "export LD_LIBRARY_PATH=/vendor/lib:/system/lib; " + command);
    }

    static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String tail(String s) {
        s = s.trim();
        return s.length() > 160 ? "…" + s.substring(s.length() - 160) : s;
    }
}
