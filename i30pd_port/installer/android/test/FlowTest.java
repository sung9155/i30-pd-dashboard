package com.i30.installer;

import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.net.SocketTimeoutException;

/** Runs Flow on the desktop against fake_adbd.py over TCP. args: PORT BASE_URL KEY_DIR install|uninstall|diag|record. Exit 3 = Flow.Stop. */
public class FlowTest {
    public static void main(String[] a) throws Exception {
        if (a[0].equals("notes")) { notes(); return; }
        if (a[0].equals("phone")) { phone(new File(a[1]), new File(a[2])); return; }
        if (a[0].equals("resume")) { resume(new File(a[1])); return; }
        if (a[0].equals("offline")) { offline(new File(a[1])); return; }
        if (a[0].equals("nohost")) { noHost(new File(a[1])); return; }
        int port = Integer.parseInt(a[0]);
        Flow.Ui ui = new Flow.Ui() {
            public void say(String m) { System.out.println(m); }
            public boolean ask(String q) {   // yes to all, but the font pack only with -Dfonts=y (its default is no)
                System.out.println("ASK " + q); return !q.equals(Flow.FONT_ASK) || "y".equals(System.getProperty("fonts")); }
            public void progress(String l, int p) { if (l == null || p == 100 || p == -1) System.out.println("PROGRESS " + p + " " + l); }
        };
        try {
            File diag = Flow.run(a[1], Flow.Mode.valueOf(a[3].toUpperCase()), new File(a[2]), u -> tcp(port), ui);
            if (diag != null) System.out.println("DIAG " + diag);
        } catch (Flow.Stop e) {
            System.out.println("STOP " + e.getMessage());
            System.exit(3);
        }
    }

    /** A new connection each time Flow looks for the car (a drive recording reconnects after a drop). */
    static Adb.Transport tcp(int port) throws IOException {
        Socket s = new Socket("127.0.0.1", port);
        return new Adb.Transport() {
            public void write(byte[] b, int off, int len) throws IOException { s.getOutputStream().write(b, off, len); }
            public int read(byte[] b, int off, int len, int timeoutMs) throws IOException {
                s.setSoTimeout(timeoutMs);
                try { int n = s.getInputStream().read(b, off, len); if (n < 0) throw new IOException("closed"); return n; }
                catch (SocketTimeoutException e) { return 0; }
            }
            public void close() throws IOException { s.close(); }
        };
    }

    /** Release info for the channel buttons: the JSON reader and the notes summary, on GitHub-shaped samples. */
    static void notes() throws Exception {
        String stable = "{\"url\":\"x\",\"author\":{\"login\":\"sung9155\"},\"tag_name\":\"v1.8.2\",\"name\":\"v1.8.2\",\"published_at\":\"2026-11-04T05:10:00Z\","
            + "\"assets\":[{\"name\":\"dashboard-i30pd-platform.apk\",\"updated_at\":\"2026-11-04T05:09:00Z\"}],"
            + "\"body\":\"## v1.8.2\\r\\n\\r\\n디젤 차의 DPF\\n\\n### 디젤 DPF\\n- PD 디젤 엔진은 표준 요청에 답하지 않아 \\\"—\\\"였습니다. 이제 [현대 전용](https://x) 요청을 `22 ED03`으로 묻습니다.\\n- 둘째\\n\\n### 설치\\n- 무시 caf\\u00e9\"}";
        String[] s = Flow.describe(stable, false, 6);
        check(s[0].equals("v1.8.2 · 2026-11-04"), "stable title: " + s[0]);
        check(s[1].equals("■ 디젤 DPF\n   PD 디젤 엔진은 표준 요청에 답하지 않아 \"—\"였습니다."), "stable summary: " + s[1]);
        String test = "{\"tag_name\":\"test\",\"name\":\"테스트 — v1.8.2 + 칸 바꾸기\",\"published_at\":\"2026-11-02T01:00:00Z\","
            + "\"assets\":[{\"name\":\"myapps-i30pd-platform.apk\",\"updated_at\":\"2026-11-03T01:00:00Z\"},{\"name\":\"dashboard-i30pd-platform.apk\",\"updated_at\":\"2026-11-05T01:00:00Z\"}],"
            + "\"body\":\"> 이 레포는 포크입니다.\\n\\n**테스트 버전 (실차 검증 전)** — 고른 사람만.\\n\\n**대시보드: A (새로)**\\n- 첫 문장입니다. 둘째 문장.\\n\\n**대시보드: B**\\n- [링크](https://y) b caf\\u00e9\\n\\n> **v1.8.2에 정식으로 들어간 것**\\n\\n**대시보드: 옛것**\\n- 옛\"}";
        String[] t = Flow.describe(test, true, 6);
        check(t[0].equals("v1.8.2 + 칸 바꾸기 · 갱신 2026-11-05"), "test title: " + t[0]);
        check(t[1].equals("■ 대시보드: A (새로)\n   첫 문장입니다.\n■ 대시보드: B\n   링크 b café"), "test summary: " + t[1]);
        check(Flow.describe(test, true, 1)[1].equals("■ 대시보드: A (새로)\n   첫 문장입니다."), "heads limit");
        // other cars (owner 12-22): apps on the PD and the AD only; 진단 기록 · 주행 기록 on any D-Audio Plus car; the CAN line only
        check(Flow.refuse("pd_kr", "daudioplus_kr", Flow.Mode.INSTALL) == null && Flow.refuse("ad_kr", "daudioplus_ad_kr", Flow.Mode.UNINSTALL) == null, "refuse: PD, AD");
        for (String p : new String[]{"js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) for (Flow.Mode m : Flow.Mode.values()) check(Flow.refuse(p, "daudioplus_" + p, m) == null, p + " (시험): " + m);
        for (String p : new String[]{"ig_kr", "ig19_kr", "ighev_kr", "os_kr", "os19_kr", "nc18_kr"}) check(Flow.silent(p, "daudiopluslow_" + p) && !Flow.silent(p, "daudioplus_" + p), p + " without Blue Link: said that no values come");
        for (String p : new String[]{"pd_kr", "ad_kr", "lffl_kr", "lfflhev_kr", "vf_kr", "ighev19_kr"}) check(!Flow.silent(p, "daudiopluslow_" + p), p + ": not said");
        File app = File.createTempFile("jsapp", ".apk");
        Files.write(app.toPath(), "PK v1.36.1 assets/cars".getBytes("UTF-8")); check(!Flow.tableIn(app, "js_kr"), "the JS: an app without its table"); check(Flow.old("os_kr").contains("이 차(os_kr)용 신호 표가 없습니다") && Flow.old("js_kr").contains("벨로스터 JS"), "what an app without the table is told");
        Files.write(app.toPath(), "PK v1.36.2 assets/cars/js_kr PK".getBytes("UTF-8")); check(Flow.tableIn(app, "js_kr") && !Flow.tableIn(app, "lffl_kr") && !Flow.tableIn(app, "adpe_kr") && !Flow.tableIn(app, "ig_kr"), "the JS: an app with it, none for the LF, the AD facelift and the IG"); app.delete();
        for (String p : new String[]{"jsn_kr", "adpe_kr2", "adpehev_kr", "lfflhev_kr2", "aeev_kr", "lf_kr", "ighev_kr2", "ighev19", "ig19_kr2", "ig_kr2", "ig", "osev_kr", "os_kr2", "nc18_kr2", "vf"}) check(Flow.refuse(p, "daudioplus_" + p, Flow.Mode.INSTALL).startsWith("설치 안 하는 차종: " + p)
                && Flow.refuse(p, "daudioplus_" + p, Flow.Mode.DIAG) == null && Flow.refuse(p, "daudioplus_" + p, Flow.Mode.RECORD) == null, "refuse: " + p + " records only");
        check(Flow.refuse("sdk_phone", "generic", Flow.Mode.DIAG) != null && Flow.refuse("pd_kr2", "daudioplus_kr", Flow.Mode.LAUNCH_DASH) != null, "refuse: not a car, launch elsewhere");
        check(Flow.canLines("a 010-1\r\n12-22 I/CAN( 1): [CAN]==========> support Can2BJSMessage\r\nb").equals("12-22 I/CAN( 1): [CAN]==========> support Can2BJSMessage\n")
                && Flow.canLines("x").startsWith("없음"), "canLines");
        // which branch's phone installer to update to: the newer one, stable on a tie, none when neither is newer or offline
        check("beta".equals(Flow.pick("2026-11-21", "2026-11-22", "2026-11-20")), "pick: beta newer");
        check("main".equals(Flow.pick("2026-11-21", "2026-11-21", "2026-11-20")), "pick: tie → main");
        check("main".equals(Flow.pick("2026-11-21", null, "2026-11-20")), "pick: beta offline");
        check(Flow.pick("2026-11-20", "2026-11-19", "2026-11-20") == null, "pick: nothing newer");
        check(Flow.pick(null, null, "2026-11-20") == null, "pick: offline");
        check(Flow.apkUrl("main").equals(Flow.RELEASES + "/latest/download/i30pd-installer-android.apk"), "apkUrl main");
        check(Flow.apkUrl("beta").equals(Flow.RELEASES + "/download/test/i30pd-installer-android.apk"), "apkUrl beta");
        // a push failure: said once, and a full navi is not sent to the cable
        check(Flow.pushFail("대시보드", "전송 실패: 내비 응답 없음").equals("대시보드 전송 실패: 내비 응답 없음\n케이블·OTG 어댑터를 확인하고 Factory Test부터 다시 하세요."), "push fail once");
        check(Flow.pushFail("대시보드", "전송 실패: No space left on device").endsWith("\n" + Flow.NO_SPACE), "push fail: full navi");
        // the APKs' sha256 from the release information (owner 12-12): only the asset's own digest
        String rel = "{\"assets\":[{\"name\":\"dashboard-i30pd-platform.apk\",\"uploader\":{\"login\":\"x\"},\"digest\":\"sha256:" + "a".repeat(64) + "\"},"
                + "{\"name\":\"myapps-i30pd-platform.apk\",\"digest\":null},{\"name\":\"i30pd-fonts.zip\",\"digest\":\"sha256:" + "b".repeat(64) + "\"}]}";
        check(("a".repeat(64)).equals(Flow.digestOf(rel, "dashboard-i30pd-platform.apk")), "digest of the dashboard");
        check(Flow.digestOf(rel, "myapps-i30pd-platform.apk") == null, "a null digest is none, not the next asset's");
        check(Flow.digestOf(rel, "seconddisplay.apk") == null && Flow.digestOf(null, "x") == null, "no asset, no information");
        System.out.println("PASS release notes");
    }
    /** [폰 앱 설치] against a file:// release: get + sha256, already latest, hash mismatch, no phone.json, no APK. */
    static void phone(File rel, File dir) throws Exception {
        Flow.Ui ui = new Flow.Ui() {
            public void say(String m) { System.out.println(m); }
            public boolean ask(String q) { throw new AssertionError("phone app asks nothing: " + q); }
        };
        rel.mkdirs();
        byte[] apk = new byte[50_000]; new java.util.Random(1).nextBytes(apk); apk[0] = 'P'; apk[1] = 'K';
        java.nio.file.Files.write(new File(rel, "seconddisplay.apk").toPath(), apk);
        File src = new File(rel, "seconddisplay.apk");
        String sha = Flow.sha256(src), base = rel.toURI().toString().replaceAll("/$", "");
        java.util.function.Consumer<String> json = h -> { try { java.nio.file.Files.write(new File(rel, "phone.json").toPath(),
                ("{\"versionCode\":14,\"versionName\":\"0.14-abc\",\"sha256\":\"" + h + "\",\"apk\":\"seconddisplay.apk\"}").getBytes("UTF-8")); }
                catch (IOException e) { throw new RuntimeException(e); } };
        java.util.function.Supplier<String> result = () -> { try { return new String(java.nio.file.Files.readAllBytes(new File(dir, "phone_result.txt").toPath()), "UTF-8"); }
                catch (IOException e) { throw new RuntimeException(e); } };
        json.accept(sha);
        File got = Flow.phoneApp(base, 13, "0.13", dir, ui);
        check(got != null && Flow.sha256(got).equals(sha) && got.getParentFile().getName().equals("update"), "phone: downloaded and checked");
        check(result.get().contains("다운로드 완료 0.14-abc sha256 확인"), "phone: result line " + result.get());
        check(Flow.phoneApp(base, 14, "0.14-abc", dir, ui) == null && result.get().contains("최신 0.14-abc"), "phone: already latest");
        // a higher version on the phone (test 0.30) is never pushed down to the offered one (stable 0.18)
        check(Flow.phoneApp(base, 30, "0.30-99190a50", dir, ui) == null && result.get().contains("최신 0.14-abc"), "phone: no downgrade");
        json.accept(sha.replace(sha.charAt(0), sha.charAt(0) == 'a' ? 'b' : 'a'));
        stop(() -> Flow.phoneApp(base, -1, null, dir, ui), "다운로드한 파일 손상 · 다시 다운로드", "phone: hash mismatch refused");
        check(!new File(dir, "update/seconddisplay.apk").exists() && result.get().contains("해시 불일치"), "phone: bad file deleted");
        json.accept(sha);
        src.delete();
        stop(() -> Flow.phoneApp(base, -1, null, dir, ui), Flow.PHONE_FAIL, "phone: no APK asset");
        check(result.get().contains("APK 다운로드 실패"), "phone: no APK result " + result.get());
        new File(rel, "phone.json").delete();
        stop(() -> Flow.phoneApp(base, -1, null, dir, ui), Flow.PHONE_FAIL, "phone: no phone.json");
        java.nio.file.Files.write(new File(rel, "phone.json").toPath(), "{\"versionCode\":14,\"sha256\":\"x\",\"apk\":\"../evil.apk\"}".getBytes("UTF-8"));
        stop(() -> Flow.phoneApp(base, -1, null, dir, ui), "i30 보조화면 정보 오류 · 잠시 뒤 다시", "phone: bad phone.json");
        System.out.println("PASS phone app");
    }
    /** download(): a transfer cut halfway goes on from there (Range → 206), a 404 is not tried again and says the code. */
    static void resume(File dir) throws Exception {
        dir.mkdirs();
        byte[] body = new byte[300_000]; new java.util.Random(2).nextBytes(body); body[0] = 'P'; body[1] = 'K';
        java.util.List<String> ranges = new java.util.ArrayList<>();
        com.sun.net.httpserver.HttpServer s = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/f.zip", x -> {
            String r = x.getRequestHeaders().getFirst("Range");
            ranges.add(String.valueOf(r));
            if (r == null) {   // the first try: the full length promised, half sent, then the connection drops
                x.sendResponseHeaders(200, body.length);
                x.getResponseBody().write(body, 0, body.length / 2);
                x.getResponseBody().flush();
                x.close();
                return;
            }
            int from = Integer.parseInt(r.replaceAll("\\D+(\\d+)-.*", "$1"));
            x.getResponseHeaders().add("Content-Range", "bytes " + from + "-" + (body.length - 1) + "/" + body.length);
            x.sendResponseHeaders(206, body.length - from);
            x.getResponseBody().write(body, from, body.length - from);
            x.close();
        });
        s.start();
        String base = "http://127.0.0.1:" + s.getAddress().getPort();
        java.util.List<String> said = new java.util.ArrayList<>();
        Flow.Ui ui = new Flow.Ui() {
            public void say(String m) { said.add(m); System.out.println(m); }
            public boolean ask(String q) { throw new AssertionError(q); }
        };
        try {
            File f = new File(dir, "f.zip");
            Flow.download(base + "/f.zip", f, ui, 0);
            check(java.util.Arrays.equals(java.nio.file.Files.readAllBytes(f.toPath()), body), "resume: same bytes " + f.length());
            check(ranges.size() == 2 && ranges.get(0).equals("null") && ranges.get(1).matches("bytes=\\d+-"), "resume: Range on the 2nd try " + ranges);
            check(said.stream().anyMatch(l -> l.startsWith("f.zip: 다시 다운로드 2/3 (")), "resume: says it tries again " + said);
            ranges.clear();
            s.createContext("/none.zip", x -> { ranges.add("404"); x.sendResponseHeaders(404, -1); x.close(); });
            try { Flow.download(base + "/none.zip", new File(dir, "none.zip"), ui, 0); throw new AssertionError("404: no stop"); }
            catch (Flow.Stop e) { check(e.getMessage().startsWith("다운로드 실패: none.zip (HTTP 404 · "), "404 message: " + e.getMessage()); }
            check(ranges.size() == 1, "404: asked once " + ranges);
        } finally { s.stop(0); }
        System.out.println("PASS download resume");
    }
    /** Why a download failed: no internet / only GitHub / something else, and what each does (retry, the kept files, the send offer). */
    static void offline(File dir) throws Exception {
        for (Exception e : new Exception[]{new java.net.UnknownHostException("github.com"), new java.net.ConnectException(), new SocketTimeoutException(), new java.net.SocketException("reset"),
                new javax.net.ssl.SSLHandshakeException("x"), new java.net.ProtocolException("unexpected end of stream"), new IOException(new java.io.EOFException())}) check(Flow.net(e), "network: " + e);
        for (Exception e : new Exception[]{new java.io.FileNotFoundException("404"), new IOException("write failed: ENOSPC"), new IOException("Server returned HTTP response code: 503"), new Flow.Stop("x")})
            check(!Flow.net(e), "not network: " + e);
        check(!Flow.netText(true).equals(Flow.netText(false)) && Flow.netText(true).contains("GitHub") && Flow.netText(false).split(" · ").length == 2, "two texts");
        boolean[] online = {false}; int[] answer = {0}; int[] asked = {0};
        java.util.List<String> said = new java.util.ArrayList<>(), kept = new java.util.ArrayList<>();
        Runnable[] onAsk = {() -> {}};
        Flow.Ui ui = new Flow.Ui() {
            public void say(String m) { said.add(m); }
            public boolean ask(String q) { return false; }   // no font pack; a kept file after an error that is not the network: no
            public boolean online() { return online[0]; }
            public int offline(String why, String k) { asked[0]++; kept.add(why + "|" + k); onAsk[0].run(); return answer[0]; }
        };
        int dead; try (java.net.ServerSocket s = new java.net.ServerSocket(0)) { dead = s.getLocalPort(); }
        int[] hits = {0}, code = {200};
        com.sun.net.httpserver.HttpServer srv = com.sun.net.httpserver.HttpServer.create();   // bound when it starts: refused until then
        srv.createContext("/", x -> { hits[0]++; byte[] b = "PK-new".getBytes("UTF-8"); if (code[0] == 200) { x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); } else x.sendResponseHeaders(code[0], -1); x.close(); });
        String base = "http://127.0.0.1:" + dead;
        System.setProperty("i30pd.api", base + "/api/");
        Flow.Car car = u -> { throw new Flow.Stop("the car"); };
        // no internet: one try, the short text, no file from before; closed: a NoNet, and the details only in the log
        try { Flow.run(base, Flow.Mode.INSTALL, dir, car, ui); throw new AssertionError("no stop"); }
        catch (Flow.NoNet e) { check(e.getMessage().equals(Flow.netText(false)), "no internet: " + e.getMessage()); }
        check(asked[0] == 1 && kept.get(0).endsWith("|null"), "asked once, no old file " + kept);
        check(said.stream().anyMatch(l -> l.contains("ConnectException")) && said.stream().noneMatch(l -> l.contains("다시 다운로드")), "details in the log " + said);
        // the files from before: chosen once for both apps
        for (String[] app : Flow.APPS) { File f = new File(dir, "stable/" + app[0]); f.getParentFile().mkdirs(); Files.write(f.toPath(), "PK-old".getBytes("UTF-8")); }
        answer[0] = Flow.KEPT; asked[0] = 0;
        stop(() -> Flow.run(base, Flow.Mode.INSTALL, dir, car, ui), "the car", "kept files: on to the car");
        check(asked[0] == 1 && !kept.get(1).endsWith("|null"), "kept: asked once, with its date " + kept);
        // the network is back: 다시 시도 downloads both, the release information too
        answer[0] = Flow.RETRY; asked[0] = 0; onAsk[0] = () -> { try { srv.bind(new java.net.InetSocketAddress("127.0.0.1", dead), 0); srv.start(); } catch (IOException e) { throw new RuntimeException(e); } };
        stop(() -> Flow.run(base, Flow.Mode.INSTALL, dir, car, ui), "the car", "retry: on to the car");
        check(asked[0] == 1 && hits[0] == 3 && new String(Files.readAllBytes(new File(dir, "stable/" + Flow.APPS[1][0]).toPath()), "UTF-8").equals("PK-new"), "retry: 2 apps + release information " + hits[0]);
        // 404 and 503 are not the network's fault, whatever the phone says: no retry window, the file's name and the code in the stop
        online[0] = false; asked[0] = 0;
        for (int c : new int[]{404, 503}) { code[0] = c;
            try { Flow.download(base + "/x.zip", new File(dir, "x.zip"), ui, 0); throw new AssertionError("no stop"); }
            catch (Flow.Stop e) { check(!(e instanceof Flow.NoNet) && e.getMessage().contains("HTTP " + c) && !e.getMessage().contains("인터넷"), c + ": " + e.getMessage()); } }
        stop(() -> Flow.phoneApp(base, -1, null, dir, ui), Flow.PHONE_FAIL, "phone: HTTP error");
        srv.stop(0);
        // internet, but no GitHub: three tries, the other text; i30 보조화면 the same
        online[0] = true; said.clear();
        try { Flow.download(base + "/x.zip", new File(dir, "x.zip"), ui, 0); throw new AssertionError("no stop"); }
        catch (Flow.NoNet e) { check(e.getMessage().equals(Flow.netText(true)) && said.stream().filter(l -> l.contains("다시 다운로드")).count() == 2, "GitHub only: " + e.getMessage() + said); }
        try { Flow.phoneApp(base, -1, null, dir, ui); throw new AssertionError("no stop"); }
        catch (Flow.NoNet e) { check(e.getMessage().equals(Flow.netText(true)), "phone: GitHub only"); }
        System.clearProperty("i30pd.api");
        System.out.println("PASS offline");
    }
    interface Call { Object run() throws Exception; }
    static void stop(Call c, String msg, String what) throws Exception {
        try { c.run(); } catch (Flow.Stop e) { check(e.getMessage().equals(msg), what + ": " + e.getMessage()); return; }
        throw new AssertionError(what + ": no stop");
    }
    /** A phone without a USB host: one question before any download or car step; 아니오 stops, 예 goes on to look for the car. */
    static void noHost(File dir) throws Exception {
        for (boolean yes : new boolean[]{false, true}) {
            int[] waited = {0};
            java.util.List<String> said = new java.util.ArrayList<>(), asked = new java.util.ArrayList<>();
            Flow.Car car = new Flow.Car() {
                public Adb.Transport waitCar(Flow.Ui u) throws Exception { waited[0]++; throw new Flow.Stop("no car here"); }
                public boolean host() { return false; }
            };
            Flow.Ui ui = new Flow.Ui() {
                public void say(String m) { said.add(m); }
                public boolean ask(String q) { asked.add(q); return yes; }
            };
            String stop = null;
            // 아니오 on an install (nothing downloaded either), 예 on [진단 기록] (no download, straight to the car)
            try { Flow.run("file:///nowhere/download", yes ? Flow.Mode.DIAG : Flow.Mode.INSTALL, dir, car, ui); } catch (Flow.Stop e) { stop = e.getMessage(); }
            check(asked.size() > 0 && asked.get(0).equals(Flow.NO_HOST), "no host: asked first " + asked);
            if (!yes) check(Flow.NO_HOST_STOP.equals(stop) && waited[0] == 0 && said.isEmpty(), "no host, 아니오: stop before anything " + said);
            else check("no car here".equals(stop) && waited[0] == 1, "no host, 예: goes on to the car " + stop);
        }
        System.out.println("PASS no USB host");
    }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
