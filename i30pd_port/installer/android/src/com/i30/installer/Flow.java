package com.i30.installer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The phone installer's steps, the same as install.ps1: get the APKs, find the car (pd_kr only),
 * check the build, push + pm install (a signature clash alone is fixed by uninstalling), open '내 앱'.
 * Also removes both apps, or only reads the car: a diagnostics file, or a drive's raw hscan recording to share.
 * No Android imports: MainActivity supplies the USB link and the screen, the desktop test a TCP link.
 */
final class Flow {
    interface Ui {
        void say(String m);
        boolean ask(String q);
        /** One line that shows how long this wait has lasted; null ends it. */
        default void waiting(String label) {}
        /** The progress bar: what is going on and how far, 0..100 (-1: no telling, a moving bar); label null hides it. */
        default void progress(String label, int pct) {}
        default boolean cancelled() { return false; }
        /** The system says this phone has working internet. Asked only after a real request failed, to say why; never stops anything by itself. */
        default boolean online() { return true; }
        /** A download that never reached GitHub: RETRY, KEPT (kept: when the file from before was downloaded, null if none) or 0 to stop. */
        default int offline(String why, String kept) { return 0; }
    }
    static final int RETRY = 1, KEPT = 2;
    interface Car {
        Adb.Transport waitCar(Ui ui) throws Exception;
        /** PackageManager.FEATURE_USB_HOST: without it Android's UsbService never starts the host side, so the car never shows up. */
        default boolean host() { return true; }
    }
    enum Mode { INSTALL, UNINSTALL, DIAG, RECORD, LAUNCH_DASH, LAUNCH_HUB }

    /** A failure the user should read as is (no stack trace). */
    static class Stop extends Exception { Stop(String m) { super(m); } }
    /** The network's fault, not the app's: [다시 시도], and no "send the log". online: the phone has internet, only GitHub did not answer. */
    static final class NoNet extends Stop { NoNet(boolean online) { super(netText(online)); } }
    static String netText(boolean online) {
        boolean ko = Locale.getDefault().getLanguage().equals("ko");
        return online ? ko ? "GitHub 연결 안 됨 · 다른 Wi-Fi나 데이터로 변경" : "Cannot reach GitHub · use another Wi-Fi or mobile data"
                : ko ? "인터넷 연결 안 됨 · Wi-Fi나 데이터 확인" : "No internet · check Wi-Fi or mobile data";
    }
    /** A failed request that got no (whole) answer: no name, no connection, a timeout, a cut. Not an HTTP error (404 is a FileNotFoundException) or a full phone. */
    static boolean net(Throwable e) {
        for (; e != null; e = e.getCause())
            if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketException || e instanceof java.net.SocketTimeoutException
                    || e instanceof javax.net.ssl.SSLException || e instanceof java.net.ProtocolException || e instanceof java.io.EOFException) return true;
        return false;
    }

    static final String VERSION = "2027-01-02.2";   // shown on screen and compared with the published source; raise on every change
    static final String RELEASES = "https://github.com/sung9155/i30-pd-dashboard/releases";
    static final String RAW = "https://raw.githubusercontent.com/sung9155/i30-pd-dashboard/";
    static final String VERIFIED_BUILD = "eng.vmadmin.20260114.084130", LOW_BUILD = "eng.vmadmin.20260114.084725",
        OLD_BUILD = "eng.vmadmin.20240205.105401";   // Blue Link D-Audio Plus, 2024-02 build: installed and values checked in the same model 2026-11-03
    static final String[][] APPS = {
            {"dashboard-i30pd-platform.apk", "com.veloster.dashboard", "대시보드"},
            {"myapps-i30pd-platform.apk", "com.veloster.carplayhub", "'내 앱'"}};
    /** [앱 띄우기]: each app's MAIN/LAUNCHER activity (the manifests), for when its icon or shortcut is gone. The dashboard closes the
     *  floating window while it is up and brings it back when left (DashboardActivity onResume/onPause), so a plain start keeps it.
     *  No full-menu icon is put in from here (owner 12-05). */
    static final String[][] LAUNCH = {
            {"com.veloster.dashboard", ".DashboardActivity", "계기판"},
            {"com.veloster.carplayhub", ".HubActivity", "'내 앱'"}};
    static String launchCmd(int app) { return "am start -n " + LAUNCH[app][0] + "/" + LAUNCH[app][1]; }
    static final String NOT_INSTALLED = "설치 안 됨 · 먼저 설치";
    /** 돌아갈 길 after an install: the dashboard tells 내 앱 whether its floating window is on, and with that, the edge button, ☆ and
     *  MODE all off, 내 앱 switches the edge button on (decided in the app: QuickEntryPolicy.wayBackNeeded). A first install gets no
     *  update broadcast, so it is asked here. -f 32: also to an app never opened (stopped). */
    static final String WAY_BACK_ASK = "am broadcast -f 32 -n com.veloster.dashboard/.BootReceiver -a com.veloster.dashboard.WAY_BACK_ASK";
    /** '내 앱' points the ☆ button here (persist.sys.key.custom); with the app gone ☆ would do nothing. */
    static final String STAR = "com.veloster.carplayhub.STAR_KEY", STAR_NONE = "com.mobis.intent.action.CUSTOM_SHORTCUT";
    static final String NAVI = "com.mnsoft.navi";   // the stock navigation; the dashboard's 내비 패치 installs over it
    /** Only these properties: a full getprop has the serial and Bluetooth addresses. */
    static final String[] PROPS = {"ro.product.name", "ro.product.device", "ro.build.product", "ro.build.version.incremental",
            "ro.build.fingerprint", "sys.usb.config", "sys.usb.state", "persist.sys.usb.config", "persist.sys.dipo.state", "persist.sys.key.custom",
            "ro.daudio.telematics.features", "ro.product.vcrm.model", "ro.product.vehicleinfo1", "ro.product.vehicleinfo2", "ro.product.name2"};   // other cars (owner 12-22): the stock CAN parser's inputs (CarModel)
    /** Cars the apps go on: the PD, the AD, the Veloster JS, the LF Sonata facelift, the AD facelift, the Grandeur IG, the Kona (two products), the Tucson TL facelift, the Venue, the Santa Fe TM and the Grandeur IG facelift (CarModel 시험; from the JS on only builds with their table, tableIn). Others, the Veloster N (jsn_kr) too: 진단 기록 · 주행 기록 only. */
    static final String[] CARS = {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"};
    static final String JS_OLD = "이 앱 파일에는 벨로스터 JS용 신호 표가 없습니다(v1.36.1 이하). 아무것도 설치하지 않았습니다. 인터넷에 연결하고 새 버전을 다시 받으세요.";
    static final String LF_OLD = "이 앱 파일에는 쏘나타 뉴 라이즈용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 새 버전을 다시 받으세요.";
    static final String IG_OLD = "이 앱 파일에는 그랜저 IG용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 새 버전을 다시 받으세요.";
    /** The cars opened later: one text. */
    static String old(String product) {
        return product.equals("js_kr") ? JS_OLD : product.equals("lffl_kr") ? LF_OLD : product.equals("adpe_kr") ? ADPE_OLD : product.equals("ig_kr") ? IG_OLD
                : "이 앱 파일에는 이 차(" + product + ")용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 새 버전을 다시 받으세요.";
    }
    static final String ADPE_OLD = "이 앱 파일에는 아반떼 AD 후기형용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 새 버전을 다시 받으세요.";
    /** The dashboard APK has this car's signal table: assets/cars/js_kr is in it from v1.36.2 on, lffl_kr from test-1225l on, adpe_kr from test-1225r on, ig_kr from test-1225s on, all three from v1.38.0 on, the Kona, the Tucson, the Venue, the Santa Fe and the Grandeur IG facelift from v1.40.0 on (test-1228f, test-1228h) (names in a ZIP are not packed). A kept, older file has not. */
    static boolean tableIn(File apk, String product) throws IOException {
        return new String(Files.readAllBytes(apk.toPath()), StandardCharsets.ISO_8859_1).contains("assets/cars/" + product);
    }
    /** The unit without Blue Link of these cars is sent no car values (CarModel.NO_TABLE). */
    static final String SILENT = "이 차의 블루링크 없는 표준형 내비는 RPM · 속도 · 온도 같은 차 값을 앱에 보내지 않습니다. 설치는 되지만 값은 전부 —로 나옵니다. 테스트 버전에는 엔진에 직접 묻는 시험 기능(설정 → 진단 → OBD로 읽기)이 있지만 실차 확인 전이라 답이 없을 수 있습니다.";
    static boolean silent(String product, String device) { return device.startsWith("daudiopluslow") && Arrays.asList("ig_kr", "ig19_kr", "ighev_kr", "os_kr", "os19_kr", "nc18_kr").contains(product); }
    /** Why this head unit is refused for the mode, or null. Any D-Audio Plus car (device daudioplus*) for the two read-only modes. */
    static String refuse(String product, String device, Mode mode) {
        for (String c : CARS) if (c.equals(product)) return null;
        if ((mode == Mode.DIAG || mode == Mode.RECORD) && device.startsWith("daudioplus")) return null;
        return device.startsWith("daudioplus") ? "설치 안 하는 차종: " + product + " · 진단 기록·주행 기록만 됨\n이 기기에는 아무것도 하지 않았습니다."
                : "i30 PD 내비(pd_kr)가 아닙니다: " + product + "\n이 기기에는 아무것도 하지 않았습니다.";
    }
    /** The stock CAN parser's boot line ("[CAN]==========> support Can2BPDMessage"): which hscan table this car uses. Only these lines
     *  are kept from the whole log (it has phone names and numbers). */
    static String canLines(String log) {
        StringBuilder b = new StringBuilder();
        for (String l : log.replace("\r", "").split("\n")) if (l.contains("support Can")) b.append(l.trim()).append('\n');
        return b.length() == 0 ? "없음 (시동 직후 다시)\n" : b.toString();
    }
    /** Our apps' tags, crashes and installs only: the whole log has phone names, numbers and contacts from Bluetooth. */
    static final String LOG_TAGS = "VehicleDash:V VNCarPlayHub:V VNQuickEntry:V NDashboard:V DtcDialog:V VNDiag:V AndroidRuntime:E PackageManager:I";   // VNDiag: a stall of either app (DiagnosticApplication)

    /** Drive recording: the receive-only hscan dumper (i30pd_port/src/com/i30/diag/HscanDump.java), shipped inside this APK. */
    static final String DUMP = "/data/local/tmp/hscandump.jar";
    static final int RECORD_SECS = 60 * 60;   // [기록 끝] ends it sooner; about 1.2 MB of text a minute, ~13x smaller zipped
    static final String[] MISSIONS = {
            "폰은 거치대에 두고 화면을 켜 둔 채 평소처럼 운전하세요. 아래는 정차 중에만, 순서는 자유:",
            "  1. 정차 중 AUTO HOLD 버튼 3번 껐다 켜기",
            "  2. 오토홀드 켠 채 평지 정차 → 브레이크 떼고 5초 → 출발",
            "  3. 오토홀드 끈 채 오르막 정차 → 브레이크 떼고 출발",
            "  4. 전자식 주차 브레이크 채운 채 오르막에서 출발",
            "  5. 신호 대기 중 기어 중립 + 클러치 뗌",
            "  6. 주차하며 후진",
            "다 했으면 [기록 끝] → 공유로 보내 주세요."};

    static String base(boolean test) { return test ? RELEASES + "/download/test" : RELEASES + "/latest/download"; }

    /** Returns the diagnostics file in DIAG mode, otherwise null. */
    static File run(String base, Mode mode, File dir, Car car, Ui ui) throws Exception { return run(base, null, mode, dir, car, ui); }
    /** The line under "차에 설치된 버전": what this run installs. title = the release line ("v1.16.2 · 2026-11-21"); a stable
     *  release whose name the car's dashboard already has says so (a test build's name is not in the release data). */
    static String wantLine(String onCar, String title, boolean test) {
        if (test) return "설치할 버전: 테스트 (" + title + ")";
        String tag = title.split(" ")[0];
        return "설치할 버전: " + tag + ((" " + onCar + " ").contains(" " + tag + " ") ? " — 차에 이미 같은 버전이 있습니다. 그대로 다시 설치합니다." : "");
    }
    /** No USB host (2026-12-11 report: OnePlus 8 Pro went through Factory Test to "USB devices: none"): said before anything else.
     *  ponytail: [그래도 시도] kept (ask, default stays a stop) for a ROM that declares the feature wrong; the report shows the answer. */
    /** pm install -r refuses a lower versionCode (test → 정식, when the test 내 앱 went up first): what to do (owner 12-12; -d after a car check). */
    static final String DOWNGRADE = "정식으로 돌아가려면 [삭제] 뒤 설치";
    static final String SYSUI = "com.android.systemui", SYSUI_LEFT = "시동 안내 화면 1초 패치가 남아 있습니다. PC 설치기 5번(시동 안내 화면 원래대로)으로 되돌리세요.";
    static final String NO_HOST = "USB 호스트(OTG) 미지원 폰 · 그래도 시도?", NO_HOST_STOP = "USB 호스트(OTG) 미지원 · PC 설치기 또는 다른 폰";
    /** want: the chosen release's title for the "설치할 버전" line, or null. */
    static File run(String base, String want, Mode mode, File dir, Car car, Ui ui) throws Exception {
        if (!car.host() && !ui.ask(NO_HOST)) throw new Stop(NO_HOST_STOP);
        File[] apk = new File[APPS.length];
        File fonts = null;
        if (mode == Mode.INSTALL) {
            ui.say("■ 앱 파일 다운로드");
            String[] rel = {releaseJson(base.endsWith("/download/test"), ui)};
            boolean[] kept = {false};
            for (int i = 0; i < APPS.length; i++) apk[i] = fetch(base, APPS[i][0], dir, ui, rel, kept);
            if (ui.ask(FONT_ASK)) fonts = fontPack(base.endsWith("/download/test"), dir, ui);
        }

        ui.say("\n■ 차 화면에서 먼저 (직접)");
        ui.say("  (1) 설정 → 시스템 정보 → 저장 공간 화면");
        ui.say("  (2) 내용 영역 좌하단 모서리 5회 탭 → 우하단 모서리 1회 탭 (엔지니어 모드)");
        ui.say("  (3) 암호 입력(차 날짜의 연도로): 2026년 0567, 2027년 1278(실차 확인 전). 안 맞으면 다른 해 암호도");
        ui.say("      → Diagnosis → Factory Test 에서  0A 01 → 65 01 → 0A 02  한 줄씩 SEND");
        ui.say("        SEND 뒤에는 칸에 남은 글자를 직접 지우고 다음 줄 입력. 자판의 [확인]은 누르지 않음");
        ui.say("      (이미 설치돼 있으면 '내 앱' → USB 디버깅 → ON 으로 대신할 수 있습니다)");
        ui.say("  (4) 폰 — OTG 어댑터(USB-C→A 암) — A-A 케이블 — 차 USB 포트 연결");

        Adb adb = connect(car, dir, ui, mode);
        try {
            String build = prop(adb, "ro.build.version.incremental");
            String car1 = prop(adb, "ro.product.name");
            if (mode == Mode.INSTALL && !car1.equals("pd_kr") && !car1.equals("ad_kr") && !tableIn(apk[0], car1)) throw new Stop(old(car1));
            if (mode == Mode.DIAG) return diag(adb, dir, ui);
            if (mode == Mode.RECORD) return record(adb, dir, car, ui);
            if (mode == Mode.LAUNCH_DASH || mode == Mode.LAUNCH_HUB) { launch(adb, mode == Mode.LAUNCH_DASH ? 0 : 1, ui); return null; }
            if (mode != Mode.UNINSTALL && !build.isEmpty() && !build.equals(VERIFIED_BUILD) && !build.equals(LOW_BUILD) && !build.equals(OLD_BUILD)
                    && !ui.ask("검증된 빌드(" + VERIFIED_BUILD + ")와 다릅니다. 값이 틀릴 수 있습니다. 그래도 계속할까요?"))
                throw new Stop("사용자 취소.");
            String onCar = versions(adb);
            ui.say("차에 설치된 버전: " + onCar);
            if (mode == Mode.INSTALL && want != null) ui.say(wantLine(onCar, want, base.endsWith("/download/test")));

            if (mode == Mode.UNINSTALL) {
                ui.say("\n■ 앱 삭제");
                // The dashboard's 내비 패치 puts the patched navigation under /data/app (the stock one is in /system/app), and only
                // the dashboard can put it back (원래대로): with the patch still on, nothing is removed.
                if (adb.shell("pm path " + NAVI, 30_000).contains("package:/data/app/"))
                    throw new Stop("내비 패치가 설치돼 있습니다. 차 화면에서 계기판 → 설정 → 내비 → 원래대로 를 먼저 한 뒤 다시 삭제하세요.\n"
                            + "지금은 아무것도 지우지 않았습니다.");
                if (prop(adb, "persist.sys.key.custom").equals(STAR)) {
                    // IModeManager.setCustomKey (transaction 34): the same call '내 앱' makes, no permission on the service side.
                    adb.shell("service call com.hkmc.micom.mode 34 s16 " + STAR_NONE, 15_000);
                    ui.say(prop(adb, "persist.sys.key.custom").equals(STAR)
                            ? "☆ 버튼: 되돌리지 못했습니다. 삭제 뒤 ☆를 길게 눌러 설정 화면에서 기능을 다시 고르세요."
                            : "☆ 버튼: 원래대로(없음) 되돌림");
                }
                for (String[] app : APPS) {
                    String o = adb.shell("pm uninstall " + app[1], 60_000);
                    if (o.contains("Success")) { ui.say(app[2] + ": 삭제됨"); continue; }
                    if (adb.shell("pm path " + app[1], 30_000).contains("package:"))
                        throw new Stop(app[2] + " 삭제 실패 (앱이 아직 차에 있습니다):\n" + o.trim());
                    ui.say(app[2] + ": 설치돼 있지 않음");
                }
                // 시동 안내 1초 (SystemUI under /data/app) is the PC installer's (4번 / 5번): this one only says so (owner 12-12)
                if (adb.shell("pm path " + SYSUI, 30_000).contains("package:/data/app/")) {
                    ui.say("\n" + SYSUI_LEFT);
                    ui.say("앱 삭제 완료. 시동 안내 화면 1초만 남아 있습니다.");
                } else ui.say("\n삭제 완료. 순정 상태로 돌아갔습니다.");
            } else {
                ui.say("\n■ 앱 설치");
                for (int i = 0; i < APPS.length; i++) install(adb, APPS[i], apk[i], ui);
                ui.say("지금 차에 설치된 버전: " + versions(adb));
                if (fonts != null) pushFonts(adb, fonts, ui);
                adb.shell(launchCmd(1), 30_000);
                adb.shell(WAY_BACK_ASK, 30_000);
                ui.say("\n완료! 차 화면 '내 앱'에서  바로가기 버튼 → 버튼 + 알림 → 저장  을 고르면");
                ui.say("가장자리 '계기판' 버튼으로 대시보드가 열립니다.");
            }
            ui.say("USB 디버깅은 시동을 껐다 켜면 저절로 꺼집니다 (계기판 '시동 때 USB 디버깅 켜기'가 꺼져 있을 때). 바로 끄려면 Factory Test에서  0A 01 → 65 00 → 0A 02");
        } finally {
            ui.progress(null, 0);   // a push that failed, or the font pack's last one, left its bar on the screen
            adb.close();
        }
        return null;
    }

    /** Opens an installed app on the car screen; installs or changes nothing. adb.shell throws on a lost link, so an empty pm path is "not there". */
    static void launch(Adb adb, int app, Ui ui) throws Exception {
        String[] a = LAUNCH[app];
        ui.say("\n■ " + a[2] + " 띄우기");
        if (!adb.shell("pm path " + a[0], 30_000).contains("package:")) throw new Stop(NOT_INSTALLED);
        String o = adb.shell(launchCmd(app), 30_000);
        if (o.contains("Error")) throw new Stop("띄우지 못함\n" + o.trim());
        ui.say(a[2] + " 열림");
        if (app == 0) ui.say("나가면 플로팅 다시 표시(켜 둔 경우)");
        ui.say("아이콘 다시: '내 앱' → 바로가기 버튼 → 버튼 + 알림");
    }

    /** USB, adb auth, and a car this mode may touch (refuse). The link is closed again when any of it fails. */
    private static Adb connect(Car car, File dir, Ui ui, Mode mode) throws Exception {
        Adb adb = new Adb(car.waitCar(ui));
        try {
            ui.say("\n■ 차와 adb 연결");
            ui.waiting("차와 연결 중");
            adb.connect(key(dir), 180_000, () -> {
                ui.say("→ 차 화면에 \"USB 디버깅 허용\" 창이 뜨면 [항상 허용]을 누르세요.");
                ui.waiting("차 화면의 허용을 기다리는 중 (최대 3분)");
            });
            ui.waiting(null);
            String product = prop(adb, "ro.product.name");
            String device = prop(adb, "ro.product.device");
            String no = refuse(product, device, mode);
            if (no != null) throw new Stop(no);
            if (!product.equals("pd_kr")) ui.say("다른 차종: " + product + (refuse(product, "", Mode.INSTALL) == null ? " (시험 · 실차에서 확인 전)" : " (기록만)"));
            String board = device.contains("daudiopluslow") ? "D-Audio Plus LOW (블루링크 없음)"
                    : device.contains("daudioplus") ? "D-Audio Plus (블루링크)" : "확인 안 됨 (" + device + ")";
            if (silent(product, device)) ui.say(SILENT);
            ui.say("차 연결됨: " + board + " / 빌드 " + prop(adb, "ro.build.version.incremental"));
            return adb;
        } catch (Exception e) {
            adb.close();
            throw e;
        }
    }

    /**
     * The raw hscan stream (receive only, nothing is sent to the car) into one text file for up to RECORD_SECS,
     * reconnecting when the link drops, then zipped for sharing. The driver taps nothing on the way: the scenes
     * are found later from the signals already decoded (standstill, brake, slope, reverse camera).
     */
    private static File record(Adb adb, File dir, Car car, Ui ui) throws Exception {
        File jar = new File(dir, "hscandump.jar");
        if (!jar.isFile()) throw new Stop("기록 도구(hscandump.jar)가 앱 안에 없습니다. 휴대폰 설치 앱을 다시 다운로드해 설치하세요.");
        File txt = new File(new File(dir, "diag"), "i30pd_drive_" + stamp("yyyyMMdd_HHmmss") + ".txt");
        if (!txt.getParentFile().isDirectory() && !txt.getParentFile().mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
        ui.say("\n■ 주행 기록 (차에는 아무것도 보내지 않고 읽기만 합니다, 최대 " + RECORD_SECS / 60 + "분)");
        for (String m : MISSIONS) ui.say(m);
        long end = System.currentTimeMillis() + RECORD_SECS * 1000L;
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(txt))) {
            o.write(("# DRIVE 휴대폰 설치 앱 " + VERSION + " / 빌드 " + prop(adb, "ro.build.version.incremental")
                    + " / 시작 " + stamp("yyyy-MM-dd HH:mm:ss") + "\n").getBytes(StandardCharsets.UTF_8));
            for (int drops = 0; ; ) {
                long left = (end - System.currentTimeMillis()) / 1000;
                if (left < 5 || ui.cancelled()) break;
                try {
                    adb.push(jar, DUMP, 60_000);
                    ui.waiting("주행 기록 중 — 다 했으면 [기록 끝]");
                    adb.shell("mkdir -p /data/local/tmp/dalvik-cache; cd /data/local/tmp; ANDROID_DATA=/data/local/tmp CLASSPATH=" + DUMP
                            + " app_process /data/local/tmp com.i30.diag.HscanDump " + left + " raw", o, 90_000);
                    break;   // the dump ran its time out (or found no hscan: ignition off)
                } catch (IOException e) {
                    if (ui.cancelled()) break;
                    o.write(("\n# DROP " + stamp("HH:mm:ss") + " " + e.getMessage() + "\n").getBytes(StandardCharsets.UTF_8));
                    o.flush();
                    adb.close();
                    if (++drops > 5) { ui.say("\n연결이 계속 끊겨 기록을 마칩니다."); break; }
                    ui.say("\n연결이 끊겼습니다 (" + e.getMessage() + "). 다시 연결합니다 — 시동과 케이블을 그대로 두세요.");
                    try { adb = connect(car, dir, ui, Mode.RECORD); }
                    catch (Exception x) { ui.say("다시 연결하지 못했습니다: " + x.getMessage()); break; }
                }
            }
        } finally {
            ui.waiting(null);
            adb.close();   // run() closes the first link again: harmless
        }
        File zip = new File(txt.getParentFile(), txt.getName().replace(".txt", ".zip"));
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
            z.putNextEntry(new java.util.zip.ZipEntry(txt.getName()));
            Files.copy(txt.toPath(), z);
        }
        ui.say("\n주행 기록을 만들었습니다 (원본 " + txt.length() / 1024 + " KB → zip " + Math.max(1, zip.length() / 1024) + " KB).");
        if (!txt.delete()) txt.deleteOnExit();
        return zip;
    }

    private static void install(Adb adb, String[] app, File apk, Ui ui) throws Exception {
        // The car keeps the installed APK byte for byte, so the same bytes mean the same version: nothing to do.
        String path = adb.shell("pm path " + app[1], 30_000).trim();
        if (path.startsWith("package:") && path.endsWith(".apk")) {
            try {
                if (Arrays.equals(adb.pull(path.substring(8), 60_000), Files.readAllBytes(apk.toPath()))) {
                    ui.say(app[2] + ": 이미 같은 버전이 설치돼 있습니다 — 건너뜀");
                    return;
                }
            } catch (IOException e) { ui.say("  (설치된 파일과 비교하지 못해 그대로 설치합니다: " + e.getMessage() + ")"); }
        }
        String remote = "/data/local/tmp/" + app[0];
        ui.say(app[2] + " (" + apk.length() / 1024 + " KB)");
        ui.say("  ① 전송 (USB)");
        String sending = app[2] + " 전송 (USB)";
        ui.waiting("① 전송 중 (최대 60초)");
        try { adb.push(apk, remote, 60_000, p -> ui.progress(sending, p)); }
        catch (IOException e) { if (ui.cancelled()) throw e; throw new Stop(pushFail(app[2], e.getMessage())); }
        ui.say("  ② 설치 (내비)");
        ui.waiting("② 설치 중 (최대 2분)");
        ui.progress(app[2] + " 설치 (내비)", -1);   // the package manager says nothing until it is done
        String o;
        try { o = adb.shell("pm install -r " + remote, 120_000); } finally { ui.progress(null, 0); }
        ui.waiting(null);
        // Only a signature clash is fixed by uninstalling; any other failure must not remove the working app.
        if (o.contains("INCONSISTENT_CERTIFICATES") || o.contains("UPDATE_INCOMPATIBLE")) {
            ui.say(app[2] + ": 기존에 다른 서명으로 설치돼 있습니다.");
            if (ui.ask(app[2] + "이(가) 다른 서명으로 설치돼 있습니다. 지우고 다시 설치할까요? (앱 설정도 지워집니다)")) {
                String u = adb.shell("pm uninstall " + app[1], 60_000);
                if (!u.contains("Success")) throw new Stop(app[2] + " 기존 앱 삭제 실패:\n" + u.trim());
                o = adb.shell("pm install -r " + remote, 120_000);
            }
        }
        adb.shell("rm -f " + remote, 15_000);
        if (!o.contains("Success")) throw new Stop(app[2] + " 설치 실패:\n" + o.trim() + (o.contains("INSUFFICIENT_STORAGE") ? "\n" + NO_SPACE : o.contains("VERSION_DOWNGRADE") ? "\n" + DOWNGRADE : ""));
        ui.say(app[2] + " 설치 완료");
    }

    static final String NO_SPACE = "내비 저장 공간 부족 · 내비의 파일·앱을 정리한 뒤 다시";
    /** A push failure: Adb's own "전송 실패: " is not said twice; a full navi (adbd's strerror) says so instead of the cable hint. */
    static String pushFail(String app, String why) {
        why = why == null ? "" : why.replaceFirst("^전송 실패: ", "");
        return app + " 전송 실패: " + why + "\n" + (why.contains("No space") ? NO_SPACE : "케이블·OTG 어댑터를 확인하고 Factory Test부터 다시 하세요.");
    }

    /** Reads only: fixed properties, our two packages' versions, our apps' log and their private error records. Masked, then saved
     *  under dir/diag. */
    private static File diag(Adb adb, File dir, Ui ui) throws Exception {
        ui.say("\n■ 진단 기록 모으기 (차에는 아무것도 바꾸지 않습니다)");
        StringBuilder b = new StringBuilder("i30 PD 진단 기록 — " + stamp("yyyy-MM-dd HH:mm") + " / 휴대폰 설치 앱 " + VERSION + "\n\n[내비]\n");
        for (String k : PROPS) b.append(k).append(": ").append(prop(adb, k)).append('\n');
        b.append("시각: ").append(adb.shell("date", 15_000).trim()).append("\n\n[앱]\n");
        for (String[] app : APPS) {
            String v = versionLines(adb.shell("dumpsys package " + app[1], 30_000));
            b.append(app[2]).append(" (").append(app[1]).append(")\n").append(v.isEmpty() ? "  설치돼 있지 않음\n" : v);
        }
        ui.waiting("기록 읽는 중");
        b.append("\n[기록: ").append(LOG_TAGS).append("]\n").append(tail(adb.shell("logcat -d -v time -s " + LOG_TAGS, 60_000), 3000));
        b.append(errorRecords(adb));
        b.append("\n[CAN 표]\n").append(canLines(adb.shell("logcat -d -v time", 60_000) + "\n" + adb.shell("logcat -b mobis -d -v time", 60_000)));
        File pr = new File(dir, "phone_result.txt");
        b.append("\n[i30 보조화면 다운로드]\n").append(pr.isFile() ? new String(Files.readAllBytes(pr.toPath()), StandardCharsets.UTF_8) : "안 함").append('\n');
        ui.waiting(null);
        File out = new File(new File(dir, "diag"), "i30pd_diag_" + stamp("yyyyMMdd_HHmmss") + ".txt");
        if (!out.getParentFile().isDirectory() && !out.getParentFile().mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
        Files.write(out.toPath(), mask(b.toString()).getBytes(StandardCharsets.UTF_8));
        ui.say("진단 기록을 만들었습니다 (" + Math.max(1, out.length() / 1024) + " KB).");
        return out;
    }

    /** Each app's own error record (com.veloster.diagnostics.ErrorLog: exception types and code places only, at most two 32 KB
     *  files in files/diagnostics). Both apps are debuggable, so run-as reads them without root; nothing is changed. */
    static String errorRecords(Adb adb) throws IOException {
        StringBuilder b = new StringBuilder("\n[앱 오류 기록]\n");
        for (String[] app : APPS)
            for (String f : new String[]{"errors.previous.log", "errors.log"}) {
                String o = adb.shell("run-as " + app[1] + " cat files/diagnostics/" + f, 15_000).replace("\r", "");
                b.append(app[2]).append(" ").append(f).append(": ");
                if (o.trim().isEmpty() || o.contains("No such file")) b.append("없음\n");
                else if (!o.startsWith("VN-ERROR")) b.append("읽지 못함 (").append(o.trim().split("\n")[0]).append(")\n");
                else b.append("\n").append(tail(o.trim(), 400));
            }
        return b.toString();
    }

    /** Both apps' versions on the car, one line. 1.5-i18n = a dashboard from before releases carried their name (up to v1.16.0). */
    static String versions(Adb adb) throws IOException {
        StringBuilder b = new StringBuilder();
        for (String[] app : APPS) {
            Matcher m = Pattern.compile("versionName=([!-~]+)").matcher(adb.shell("dumpsys package " + app[1], 30_000));
            String n = m.find() ? m.group(1) : "없음";
            b.append(b.length() == 0 ? "" : " · ").append(app[2]).append(' ').append(n.equals("1.5-i18n") ? "v1.16.0 이하" : n);
        }
        return b.toString();
    }

    static String versionLines(String dumpsys) {
        StringBuilder b = new StringBuilder();
        for (String l : dumpsys.split("\n"))
            if (l.matches(".*(versionCode|versionName|firstInstallTime|lastUpdateTime|codePath)=.*") && b.indexOf(l.trim()) < 0)
                b.append("  ").append(l.trim()).append('\n');
        return b.toString();
    }

    static String tail(String text, int lines) {
        String[] l = text.split("\n");
        return String.join("\n", Arrays.copyOfRange(l, Math.max(0, l.length - lines), l.length)) + "\n";
    }

    /** What could still identify a person in our own log lines: the phone app's masking (Report.mask: MAC addresses, Korean
     *  mobile numbers, mail addresses, device numbers). */
    static String mask(String t) { return com.veloster.diagnostics.Report.mask(t); }

    private static String stamp(String f) { return new SimpleDateFormat(f, Locale.US).format(new Date()); }

    private static String prop(Adb adb, String k) throws IOException { return adb.shell("getprop " + k, 15_000).trim(); }

    /** Downloads into a per-channel folder and keeps the file, so a weak signal in the car can fall back to it. */
    /** The channel's release information for the APKs' sha256 (owner 12-12), or null when it cannot be read: then the check is
     *  skipped (said), the download still goes on. */
    static String releaseJson(boolean test, Ui ui) {
        try { return get(api() + (test ? "tags/test" : "latest"), 15_000); }
        catch (IOException e) { ui.say("릴리스 정보를 못 받아 SHA-256 확인은 건너뜁니다"); return null; }
    }
    /** An asset's sha256 in the release information (GitHub's "digest"), or null when it has none: only before the next asset's
     *  "name" (an asset with no digest must not take the next one's). */
    static String digestOf(String json, String name) {
        int at = json == null ? -1 : json.indexOf("\"" + name + "\"");
        int next = at < 0 ? -1 : json.indexOf("\"name\"", at + name.length() + 2), k = at < 0 ? -1 : json.indexOf("\"digest\"", at);
        String d = k < 0 || next >= 0 && k > next ? null : field(json, "digest", at);
        return d != null && d.matches("sha256:[0-9a-f]{64}") ? d.substring(7) : null;
    }
    static final String DIGEST_STOP = "다운로드한 파일이 릴리스 정보(SHA-256)와 다릅니다. 설치하지 않았습니다. 잠시 뒤 다시 하세요.";
    /** rel[0]: releaseJson, asked again after a [다시 시도]. kept[0]: the files from before were chosen, so the next app's too, without asking. */
    private static File fetch(String base, String name, File dir, Ui ui, String[] rel, boolean[] kept) throws Exception {
        File cache = new File(dir, base.endsWith("/test") ? "test" : "stable");
        if (!cache.isDirectory() && !cache.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
        File dst = new File(cache, name), part = new File(cache, name + ".part");
        String old = dst.isFile() ? new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(new Date(dst.lastModified())) : null;
        while (!kept[0] || old == null) {
            try {
                download(base + "/" + name, part, ui);
                break;
            } catch (NoNet e) {
                if (ui.cancelled()) throw e;
                int a = ui.offline(e.getMessage(), old);
                if (a == RETRY) { if (rel[0] == null) rel[0] = releaseJson(base.endsWith("/test"), ui); continue; }
                if (a != KEPT || old == null) throw e;
                kept[0] = true;
            } catch (Stop e) {
                if (old == null || ui.cancelled()) throw e;
                ui.say(e.getMessage());
                if (!ui.ask(name + "을(를) 다운로드하지 못했습니다. 이전에 다운로드한 파일(" + old + ")로 계속할까요?")) throw e;
                ui.say(name + ": 이전에 다운로드한 파일을 씁니다");
                return dst;
            }
        }
        if (kept[0] && old != null) { ui.say(name + ": 이전에 다운로드한 파일을 씁니다 (" + old + ")"); return dst; }
        String want = digestOf(rel[0], name);   // a fresh download only: a kept file was checked when it came, and may be an older release's
        if (want != null && !sha256(part).equals(want)) {
            if (!part.delete()) part.deleteOnExit();
            throw new Stop(name + ": " + DIGEST_STOP);
        }
        Files.move(part.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return dst;
    }

    static final int TRIES = 3;
    /** Up to TRIES tries; a dropped one goes on from the bytes already saved (Range, when the server answers 206) — the 13 MB font
     *  pack failed once on a phone where the two APKs came through (2026-12-10). The failure says the file, the HTTP code and how
     *  far it got, in its first line (that line is what the font pack's skip line shows). */
    static void download(String url, File dst, Ui ui) throws Exception { download(url, dst, ui, 2_000); }
    static void download(String url, File dst, Ui ui, long pauseMs) throws Exception {
        String name = dst.getName().replace(".part", ""), what = name + " 다운로드 중", why = null;
        long got = 0;
        boolean net = false;
        for (int t = 1; t <= TRIES; t++) {
            if (ui.cancelled()) throw new Stop("취소했습니다.");
            int code = -1; long size = -1;
            try {
                URLConnection c = new URL(url).openConnection();
                c.setConnectTimeout(15_000);
                c.setReadTimeout(30_000);
                if (got > 0) c.setRequestProperty("Range", "bytes=" + got + "-");
                if (c instanceof java.net.HttpURLConnection) code = ((java.net.HttpURLConnection) c).getResponseCode();
                boolean resume = got > 0 && code == 206;
                if (!resume) got = 0;
                long len = c.getContentLengthLong();
                size = len < 0 ? -1 : got + len;
                int last = -1;
                ui.progress(what, size > 0 ? (int) (got * 100 / size) : -1);
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dst, resume)) {
                    byte[] b = new byte[16 * 1024];
                    for (int n; (n = in.read(b)) > 0; ) {
                        if (ui.cancelled()) throw new Stop("취소했습니다.");
                        out.write(b, 0, n); got += n;
                        if (size > 0 && (int) (got * 100 / size) != last) ui.progress(what, last = (int) Math.min(100, got * 100 / size));
                    }
                }
                if (size > 0 && got < size) throw new java.io.EOFException("중간에 끊김");
                why = null;
                break;
            } catch (IOException e) {
                why = (code > 0 ? "HTTP " + code + " · " : "") + got / 1024 + (size > 0 ? " / " + size / 1024 : "") + " KB · " + e;
                net = code < 400 && net(e);
                if (net && got == 0 && !ui.online()) break;   // no internet to begin with: say so at once
                // missing (404, a file:// path that is not there): another try gets the same answer
                if (e instanceof java.io.FileNotFoundException || code >= 400 && code < 500 && code != 408 && code != 429 || t == TRIES) break;
                ui.say(name + ": 다시 다운로드 " + (t + 1) + "/" + TRIES + (got > 0 ? " (" + got / 1024 + " KB부터)" : "") + " · " + e.getClass().getSimpleName());
                Thread.sleep(pauseMs * t);
            } finally { ui.progress(null, 0); }
        }
        if (why != null && net) { ui.say("다운로드 실패: " + name + " (" + why + ")\n" + url); throw new NoNet(ui.online()); }   // the details: in the log only
        if (why != null) throw new Stop("다운로드 실패: " + name + " (" + why + ")\n" + url);
        // An APK (and the font pack) is a ZIP ('PK'); this rejects a saved 404 page.
        byte[] magic = new byte[2];
        try (InputStream in = new FileInputStream(dst)) { if (in.read(magic) != 2) magic[0] = 0; }
        if (magic[0] != 'P' || magic[1] != 'K') throw new Stop("다운로드한 파일 형식 오류: " + name + " (" + dst.length() + " B)\n" + url);
        ui.say(name + ": 다운로드 완료 (" + dst.length() / 1024 + " KB)");
    }

    /** 글꼴 팩 (owner 2026-12-09, default no): the extra fonts that are not in the dashboard APK (설정 → 글꼴 '글꼴 팩 필요'). The
     *  channel's i30pd-fonts.zip (scripts/fontpack.py), its sha256 checked against the release's asset digest, unzipped, and each
     *  file against the pack's SHA256SUMS. Returns the folder, or null after saying why: it never stops the install. */
    static final String FONT_ASK = "글꼴 팩도 넣을까요? (추가 글꼴 8종, 약 13 MB)", FONT_ZIP = "i30pd-fonts.zip",
            FONT_PREFIX = "i30dashboard/fonts/", FONT_DIR = "/sdcard/" + FONT_PREFIX;
    /** The release API; the desktop test points it at a folder (-Di30pd.api=file:///...). */
    static String api() { return System.getProperty("i30pd.api", API); }
    static File fontPack(boolean test, File dir, Ui ui) throws Exception {
        ui.say("■ 글꼴 팩 다운로드");
        File zip = new File(dir, FONT_ZIP), out = new File(dir, "fonts");
        try {
            String json = get(api() + (test ? "tags/test" : "latest"), 15_000);
            int at = json.indexOf("\"" + FONT_ZIP + "\"");
            String digest = at < 0 ? null : field(json, "digest", at), url = at < 0 ? null : field(json, "browser_download_url", at);
            if (digest == null || !digest.matches("sha256:[0-9a-f]{64}") || url == null) { ui.say("글꼴 팩: 이 버전에는 없어 건너뜁니다"); return null; }
            download(url, zip, ui);
            if (!sha256(zip).equals(digest.substring(7))) { ui.say("글꼴 팩: 다운로드한 파일이 릴리스 정보와 달라 건너뜁니다"); return null; }
            File[] old = out.listFiles();
            if (old != null) for (File f : old) if (!f.delete()) throw new IOException("지우지 못함 " + f);
            if (!out.isDirectory() && !out.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
            try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new FileInputStream(zip))) {
                for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    String n = e.getName().startsWith(FONT_PREFIX) ? e.getName().substring(FONT_PREFIX.length()) : "";
                    if (!n.matches("[\\w.-]+") || n.startsWith(".")) continue;   // only plain names in that folder
                    Files.copy(z, new File(out, n).toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            File sums = new File(out, "SHA256SUMS");
            int ok = 0;
            for (String l : sums.isFile() ? Files.readAllLines(sums.toPath(), StandardCharsets.UTF_8) : java.util.Collections.<String>emptyList()) {
                Matcher m = Pattern.compile("([0-9a-f]{64})  (.+)").matcher(l.trim());
                if (!m.matches()) continue;
                File f = new File(out, m.group(2));
                if (!f.isFile() || !sha256(f).equals(m.group(1))) { ok = 0; break; }
                ok++;
            }
            if (ok == 0) { ui.say("글꼴 팩: 안의 파일이 SHA256SUMS와 달라 건너뜁니다"); return null; }
            ui.say("글꼴 팩: 다운로드 완료, 확인함 (" + ok + "개)");
            return out;
        } catch (Exception e) {
            if (ui.cancelled()) throw e;
            ui.say("글꼴 팩: 다운로드하지 못해 건너뜁니다 · " + (e instanceof Stop ? e.getMessage() : e.toString()).split("\n")[0]);
            return null;
        } finally { if (!zip.delete()) zip.deleteOnExit(); }
    }
    /** Pushes the checked pack to FONT_DIR; a file the car already has at the same size is skipped. ponytail: size only (no
     *  sha256sum on the car); the dashboard checks every font's SHA-256 before it installs one. */
    static void pushFonts(Adb adb, File src, Ui ui) throws Exception {
        ui.say("\n■ 글꼴 팩");
        java.util.Map<String, Long> have = new java.util.HashMap<>();
        Matcher m = Pattern.compile("\\s(\\d+)\\s+\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d (\\S+)\\s*$", Pattern.MULTILINE).matcher(adb.shell("ls -l " + FONT_DIR, 15_000));
        while (m.find()) have.put(m.group(2), Long.parseLong(m.group(1)));
        File[] fs = src.listFiles();
        Arrays.sort(fs);
        int n = 0, skip = 0;
        for (File f : fs) {
            if (have.containsKey(f.getName()) && have.get(f.getName()) == f.length()) { skip++; continue; }
            try { adb.push(f, FONT_DIR + f.getName(), 60_000, p -> ui.progress("글꼴 팩 전송", p)); }
            catch (IOException e) { if (ui.cancelled()) throw e; ui.say("글꼴 팩: " + f.getName() + " 전송 실패. 앱은 그대로 씁니다"); return; }
            n++;
        }
        ui.say("글꼴 팩: 차 " + FONT_DIR + " (새로 " + n + " · 이미 있음 " + skip + "). 계기판 → 설정 → 글꼴");
    }

    /** [i30 보조화면 설치]: the phone app (apps/seconddisplay). Stable: the latest release's seconddisplay.apk + phone.json
     *  (v1.30.0 on); test: the phone-test pre-release (docs/PHONE_RELEASE.md). Nothing here touches a car. */
    static final String PHONE_PKG = "com.i30pd.seconddisplay", PHONE_APK = "seconddisplay.apk";
    static String phoneBase(boolean test) { return test ? RELEASES + "/download/phone-test" : RELEASES + "/latest/download"; }
    static final String PHONE_FAIL = "다운로드 실패 · 잠시 뒤 다시";
    /** phone.json, then the APK it names, checked against its sha256. installed: the phone's versionCode (-1 none). Returns the APK,
     *  or null when the phone already has that version. The result line goes to dir/phone_result.txt for [진단 기록]. */
    static File phoneApp(String base, long installed, String installedName, File dir, Ui ui) throws Exception {
        String result = "실패";
        try {
            String json;
            try { json = get(base + "/phone.json", 15_000); } catch (IOException e) { ui.say(result = "phone.json 다운로드 실패 (" + e + ")"); throw net(e) ? new NoNet(ui.online()) : new Stop(PHONE_FAIL); }
            Matcher code = Pattern.compile("\"versionCode\"\\s*:\\s*(\\d+)").matcher(json);
            String name = field(json, "versionName", 0), sha = field(json, "sha256", 0), apk = field(json, "apk", 0);
            if (!code.find() || sha == null || !sha.matches("[0-9a-fA-F]{64}") || !PHONE_APK.equals(apk)) {
                result = "phone.json 형식 오류"; throw new Stop("i30 보조화면 정보 오류 · 잠시 뒤 다시");
            }
            long want = Long.parseLong(code.group(1));
            // a higher versionCode already on the phone (e.g. test 0.30, stable 0.18): never offer the lower one
            if (installed >= want) { result = "최신 " + name; ui.say("이미 최신 (" + short_(installedName) + ")"); return null; }
            ui.say("i30 보조화면: 설치된 버전 " + (installed < 0 ? "없음" : short_(installedName)) + " · 최신 버전 " + short_(name));
            File cache = new File(dir, "update");   // DiagProvider serves update/ to the system installer
            if (!cache.isDirectory() && !cache.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
            File dst = new File(cache, PHONE_APK);
            try { download(base + "/" + PHONE_APK, dst, ui); }
            catch (Stop e) { result = "APK 다운로드 실패 (" + e.getMessage().replace('\n', ' ') + ")"; if (!dst.delete()) dst.deleteOnExit(); if (e instanceof NoNet) throw e; ui.say(result); throw new Stop(PHONE_FAIL); }
            String got = sha256(dst);
            if (!got.equalsIgnoreCase(sha)) {
                result = "해시 불일치 " + got;
                if (!dst.delete()) dst.deleteOnExit();
                throw new Stop("다운로드한 파일 손상 · 다시 다운로드");
            }
            result = "다운로드 완료 " + name + " sha256 확인";
            return dst;
        } finally {
            try { Files.write(new File(dir, "phone_result.txt").toPath(), (stamp("yyyy-MM-dd HH:mm") + " " + result).getBytes(StandardCharsets.UTF_8)); }
            catch (IOException ignored) { /* only for the diagnostics line */ }
        }
    }
    /** "0.30-99190a50" → "0.30": the version without the build's commit. */
    static String short_(String v) { return v == null ? "?" : v.replaceFirst("-.*", ""); }
    static String sha256(File f) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[16 * 1024]; for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n); }
        StringBuilder s = new StringBuilder();
        for (byte x : md.digest()) s.append(String.format("%02x", x));
        return s.toString();
    }
    /** A small text file (phone.json); any HTTP error is an IOException. */
    static String get(String url, int timeout) throws IOException {
        URLConnection c = new URL(url).openConnection();
        c.setConnectTimeout(timeout);
        c.setReadTimeout(timeout);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n); }
        return o.toString("UTF-8");
    }

    static final String API = "https://api.github.com/repos/sung9155/i30-pd-dashboard/releases/";
    /** What a channel installs, for the screen: {"v1.8.2 · 2026-11-04", summary} for stable, {test title " · 갱신 " upload
     *  date, summary} for test. Same rules as the PC installers (install.ps1, 설치.command). */
    static String[] release(boolean test, int heads) throws IOException { return describe(get(API + (test ? "tags/test" : "latest"), 8_000), test, heads); }
    static String[] describe(String json, boolean test, int heads) {
        String tag = field(json, "tag_name", 0), name = field(json, "name", json.indexOf("\"tag_name\"")), body = field(json, "body", 0);
        String date = field(json, "published_at", 0);
        int dash = json.indexOf("\"dashboard-i30pd-platform.apk\"");
        if (test && dash >= 0) { String up = field(json, "updated_at", dash); if (up != null) date = up; }   // test: when its APK was last replaced
        date = date == null ? "" : date.substring(0, Math.min(10, date.length()));
        String title = test ? (name == null ? "test" : name.replaceFirst("^테스트\\s*[—-]\\s*", "")) + " · 갱신 " + date : tag + " · " + date;
        return new String[]{title, summary(body == null ? "" : body, heads)};
    }
    /** The string value of "key" at or after from (JSON escapes decoded), or null. */
    static String field(String json, String key, int from) {
        int k = json.indexOf("\"" + key + "\"", Math.max(0, from));
        if (k < 0) return null;
        int i = k + key.length() + 2;
        while (i < json.length() && (json.charAt(i) == ' ' || json.charAt(i) == ':')) i++;
        if (i >= json.length() || json.charAt(i) != '"') return null;
        StringBuilder b = new StringBuilder();
        for (i++; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (ch == '"') return b.toString();
            if (ch != '\\') { b.append(ch); continue; }
            char e = json.charAt(++i);
            switch (e) {
                case 'n': b.append('\n'); break;
                case 'r': break;
                case 't': b.append('\t'); break;
                case 'u': b.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16)); i += 4; break;
                default: b.append(e);
            }
        }
        return null;
    }
    /** The release notes in a few lines: each section (### or a **bold** line) with its first bullet's first sentence,
     *  up to heads sections, stopping at the install / signature sections or the test notes' history ("> ..."). */
    static String summary(String body, int heads) {
        StringBuilder b = new StringBuilder();int n = 0;boolean want = false;
        for (String raw : body.split("\r?\n")) {
            String l = raw.trim();
            if (n > 0 && (l.startsWith("> ") || l.startsWith("### 설치") || l.startsWith("### 서명"))) break;
            String h = l.startsWith("### ") ? l.substring(4) : l.length() > 4 && l.startsWith("**") && l.endsWith("**") ? l.substring(2, l.length() - 2) : null;
            if (h != null) { if (n == heads) break; n++; b.append("■ ").append(clean(h)).append('\n'); want = true; continue; }
            if (want && l.startsWith("- ")) { b.append("   ").append(shorten(clean(l.substring(2)))).append('\n'); want = false; }
        }
        return b.toString().trim();
    }
    private static String clean(String t) { return t.replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1").replace("**", "").replace("`", ""); }
    private static String shorten(String t) {
        int i = t.indexOf("다. ");
        if (i < 0) i = t.indexOf(". ");
        if (i >= 0) t = t.substring(0, i + 2).trim();
        return t.length() > 90 ? t.substring(0, 89) + "…" : t;
    }

    /** The phone installer's VERSION on main (stable) and beta (test), from the published source; null for a branch not reached. */
    static String[] newerVersions() {
        String[] v = new String[2];
        String[] branches = {"main", "beta"};
        for (int i = 0; i < 2; i++) {
            try {
                URLConnection c = new URL(RAW + branches[i] + "/i30pd_port/installer/android/src/com/i30/installer/Flow.java").openConnection();
                c.setConnectTimeout(5_000);
                c.setReadTimeout(5_000);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n); }
                Matcher m = Pattern.compile("VERSION = \"([^\"]+)\"").matcher(o.toString("UTF-8"));
                if (m.find()) v[i] = m.group(1);
            } catch (IOException ignored) { /* offline or not published on that branch yet */ }
        }
        return v;
    }
    /** The branch to update to: the newer of the two, stable on a tie; null when neither is newer than mine. */
    static String pick(String mainVer, String betaVer, String mine) {
        boolean m = mainVer != null && mainVer.compareTo(mine) > 0, b = betaVer != null && betaVer.compareTo(mine) > 0;
        if (m && b) return betaVer.compareTo(mainVer) > 0 ? "beta" : "main";
        return m ? "main" : b ? "beta" : null;
    }
    /** Where that branch's phone installer APK is published: the stable release, or the test pre-release. */
    static String apkUrl(String branch) {
        return RELEASES + (branch.equals("main") ? "/latest/download/" : "/download/test/") + "i30pd-installer-android.apk";
    }

    /** This phone's adb key, kept so the car's "항상 허용" holds next time. */
    static KeyPair key(File dir) throws Exception {
        File priv = new File(dir, "adbkey"), pub = new File(dir, "adbkey.pub");
        KeyFactory f = KeyFactory.getInstance("RSA");
        if (priv.isFile() && pub.isFile())
            return new KeyPair(f.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(pub.toPath()))),
                    f.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(priv.toPath()))));
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair k = g.generateKeyPair();
        Files.write(priv.toPath(), k.getPrivate().getEncoded());
        Files.write(pub.toPath(), k.getPublic().getEncoded());
        return k;
    }
}
