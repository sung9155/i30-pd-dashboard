package com.i30.installer;

import android.app.Activity;
import android.app.AlertDialog;
import com.veloster.vehicle.Win;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.veloster.diagnostics.Report;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/** One screen, dark like the dashboard: header (icon, version), a band when this app has a newer version ([업데이트]),
 *  the two channel cards (what each installs now, 새로고침), 설치 / 삭제 / 취소 / 진단 기록 / 주행 기록 / 공유, a wait line with seconds,
 *  and the running log. The steps live in Flow. */
public class MainActivity extends Activity implements Flow.Ui, Flow.Car {
    // the dashboard's dark palette (installer spec 2026-11-20)
    static final int BG = 0xff101315, CARD = 0xff1c303b, CARD_OFF = 0xff161b1e, ACCENT = 0xffa4d9ef, LINE = 0xff233b46,
            GO = 0xff3ddc84, GO_TEXT = 0xff06140c, BAND = 0xff3a3226, AMBER = 0xffffb84d, LOG_BG = 0xff040506, DIM = 0xff8fa0a8,
            TEXT = 0xffe8eef0, FACE = 0xff202023;   // FACE: B's button face (Look.S2)
    private static final int LOG_MIN = 96;   // dp
    private TextView log;
    private ScrollView scroll;
    private TextView installBtn, removeBtn, launchBtn, diagBtn, recordBtn, cancelBtn, refreshBtn, updateBtn;
    private TextView waitLine;
    private TextView barLabel;
    private android.widget.ProgressBar bar;
    private String waitLabel;   // UI thread only
    private long waitStart;
    private final AtomicBoolean cancel = new AtomicBoolean();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (waitLabel == null) { waitLine.setVisibility(View.GONE); return; }
            waitLine.setText("⏳ " + waitLabel + "  " + (android.os.SystemClock.elapsedRealtime() - waitStart) / 1000 + "초");
            waitLine.postDelayed(this, 1000);
        }
    };
    private boolean testSel;   // UI thread only: the 테스트 card is picked
    private LinearLayout stableCard, testCard;
    private TextView stableTitle, testTitle;
    private LinearLayout band, sendBand;
    private TextView bandText, sendText, sendBtn;
    private volatile boolean recording, busy;
    private float dp;

    private int dp(float v) { return Math.round(v * dp); }
    /** A rounded box; stroke 0 for none. Pressed: a little lighter. */
    private android.graphics.drawable.Drawable box(int fill, int stroke, float radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, shape(blend(fill, 0xffffffff, 0.12f), stroke, radius));
        s.addState(new int[0], shape(fill, stroke, radius));
        return s;
    }
    private GradientDrawable shape(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1.5f), stroke);
        return g;
    }
    private static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t),
                bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xff000000 | r << 16 | g << 8 | bl;
    }
    private TextView text(String t, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private static LinearLayout.LayoutParams lp(int w, int h, float weight, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.topMargin = top;
        return p;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Report.install(reportDir(), Flow.VERSION);   // an uncaught exception leaves a record; the next start offers [기록 보내기]
        dp = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(BG);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        head.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(12), 0, 0, 0);
        names.addView(text("i30 대시보드 설치", 19, TEXT, true));
        names.addView(text("휴대폰 · " + Flow.VERSION, 12, DIM, false));
        head.addView(names);
        root.addView(head);

        // a newer phone installer: one band with [업데이트] (download, check, hand to the system installer)
        band = new LinearLayout(this);
        band.setGravity(Gravity.CENTER_VERTICAL);
        band.setBackground(shape(BAND, 0, 12));
        band.setPadding(dp(12), dp(8), dp(8), dp(8));
        bandText = text("", 13, AMBER, true);
        band.addView(bandText, new LinearLayout.LayoutParams(0, -2, 1));
        updateBtn = button(band, "업데이트", AMBER, BG, 0, v -> update());
        updateBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(36)));
        updateBtn.setPadding(dp(14), 0, dp(14), 0);
        updateBtn.setTypeface(Typeface.DEFAULT_BOLD);
        band.setVisibility(View.GONE);
        root.addView(band, lp(-1, -2, 0, dp(12)));
        // a run that failed, or a crash the last time: one line with [기록 보내기] (what goes is shown first)
        sendBand = new LinearLayout(this);
        sendBand.setGravity(Gravity.CENTER_VERTICAL);
        sendBand.setBackground(shape(BAND, 0, 12));
        sendBand.setPadding(dp(12), dp(8), dp(8), dp(8));
        sendText = text("", 13, AMBER, true);
        sendBand.addView(sendText, new LinearLayout.LayoutParams(0, -2, 1));
        sendBtn = button(sendBand, "기록 보내기", AMBER, BG, 0, v -> report());
        sendBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(36)));
        sendBtn.setPadding(dp(14), 0, dp(14), 0);
        sendBtn.setTypeface(Typeface.DEFAULT_BOLD);
        sendBand.setVisibility(View.GONE);
        root.addView(sendBand, lp(-1, -2, 0, dp(8)));
        netBand = text("", 14, AMBER, true);   // no internet, or no GitHub: gone by itself when a request is answered again
        netBand.setBackground(shape(BAND, 0, 12));
        netBand.setPadding(dp(12), dp(12), dp(12), dp(12));
        netBand.setVisibility(View.GONE);
        root.addView(netBand, lp(-1, -2, 0, dp(8)));

        TextView warn = text("현대자동차 공식 앱이 아닙니다. 보증/AS 불이익이 있을 수 있고 책임은 본인에게 있습니다. 정차 · 시동 켠 상태에서 하세요.\n"
                + "준비물: OTG 어댑터(USB-C → USB-A 암) + A-A 케이블. 폰 설정에 OTG 켜기가 있으면 켜 두세요.", 12, DIM, false);
        root.addView(warn, lp(-1, -2, 0, dp(12)));
        if (!host()) root.addView(text(Flow.NO_HOST_STOP, 13, AMBER, true), lp(-1, -2, 0, dp(8)));   // before any step on the car

        stableTitle = text("", 15, TEXT, true);
        stableCard = card(stableTitle, "실차에서 확인된 버전", false);
        root.addView(stableCard, lp(-1, -2, 0, dp(12)));
        testTitle = text("", 15, TEXT, true);
        testCard = card(testTitle, "새 기능, 실차 검증 전", true);
        root.addView(testCard, lp(-1, -2, 0, dp(8)));
        // what each channel installs right now (GitHub release: version, date, the notes in a few lines): one line here,
        // the notes in a dialog on a tap, so they never squeeze the progress log below
        notes = text("버전 정보 불러오는 중...", 13, ACCENT, false);
        notes.setPadding(dp(2), dp(8), 0, dp(8));
        notes.setOnClickListener(v -> notesDialog());
        LinearLayout notesRow = new LinearLayout(this);   // the line and 새로고침 beside it: a release published while the app is open shows without restarting
        notesRow.setGravity(Gravity.CENTER_VERTICAL);
        notesRow.addView(notes, new LinearLayout.LayoutParams(0, -2, 1));
        refreshBtn = button(notesRow, "↻ 새로고침", BG, DIM, 0, v -> refresh(true));
        refreshBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(36)));
        refreshBtn.setPadding(dp(10), 0, dp(4), 0);
        root.addView(notesRow, lp(-1, -2, 0, dp(2)));

        LinearLayout go = new LinearLayout(this);
        installBtn = button(go, "설치", GO, GO_TEXT, 0, v -> start(Flow.Mode.INSTALL));
        installBtn.setTextSize(17);
        installBtn.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(go, lp(-1, dp(52), 0, dp(4)));
        LinearLayout buttons = new LinearLayout(this);
        // one tap next to [취소] used to wipe both apps: asked first
        removeBtn = button(buttons, "삭제", BG, TEXT, LINE, v -> new Win(this)
                .setMessage("차에서 i30 계기판과 '내 앱', 그 설정을 지웁니다.")
                .setPositiveButton("삭제", (d, w) -> start(Flow.Mode.UNINSTALL)).setNegativeButton("취소", null).show());
        launchBtn = button(buttons, "앱 띄우기", BG, TEXT, LINE, v -> new Win(this)
                .setTitle("앱 띄우기 · 아이콘이 사라졌을 때")
                .setItems(new String[]{"계기판", "내 앱"}, (d, w) -> start(w == 0 ? Flow.Mode.LAUNCH_DASH : Flow.Mode.LAUNCH_HUB)).show());
        cancelBtn = button(buttons, "취소", BG, TEXT, LINE, v -> { cancel.set(true); on(cancelBtn, false); say(recording ? "\n기록을 마무리하는 중..." : "\n취소하는 중..."); });
        root.addView(buttons, lp(-1, dp(42), 0, dp(8)));
        LinearLayout report = new LinearLayout(this);
        diagBtn = button(report, "진단 기록", BG, TEXT, LINE, v -> start(Flow.Mode.DIAG));
        recordBtn = button(report, "주행 기록", BG, TEXT, LINE, v -> start(Flow.Mode.RECORD));
        button(report, "공유", BG, TEXT, LINE, v -> new Thread(() -> {
            try { share(save("i30pd_log_", "")); } catch (IOException e) { say("기록 저장 실패: " + e.getMessage()); }
        }).start());
        button(report, t("문제 신고", "Report"), BG, TEXT, LINE, v -> report());   // 보낸 신고 and their answers too (owner 12-25)
        root.addView(report, lp(-1, dp(42), 0, dp(6)));
        // the phone app (no car needed): stable = the latest release's APK, test = phone-test
        phoneRow = new LinearLayout(this);
        phoneBtn = button(phoneRow, "i30 보조화면 설치", BG, ACCENT, ACCENT, v -> phoneInstall());
        root.addView(phoneRow, lp(-1, dp(42), 0, dp(6)));
        // how to update the car app over Bluetooth (an in-app text, readable offline)
        LinearLayout guideRow = new LinearLayout(this);
        button(guideRow, ko() ? "블루투스 업데이트 방법" : "Bluetooth update guide", BG, AMBER, AMBER, v -> btGuide());
        root.addView(guideRow, lp(-1, dp(42), 0, dp(6)));
        waitLine = text("", 13, AMBER, true);
        waitLine.setVisibility(View.GONE);
        root.addView(waitLine, lp(-1, -2, 0, dp(8)));
        barLabel = text("", 13, TEXT, true);
        bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GO));
        barLabel.setVisibility(View.GONE); bar.setVisibility(View.GONE);
        root.addView(barLabel, lp(-1, -2, 0, dp(8)));
        root.addView(bar, lp(-1, dp(10), 0, dp(4)));

        log = text("", 12, DIM, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        log.setPadding(dp(12), dp(10), dp(12), dp(10));
        scroll = new ScrollView(this) {   // takes the space the rest leaves; no space left (landscape, large text): LOG_MIN, and the page scrolls
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? h : MeasureSpec.makeMeasureSpec(dp(LOG_MIN), MeasureSpec.EXACTLY));
            }
        };
        scroll.setNestedScrollingEnabled(true);   // a drag on the log moves the log first, then the page
        scroll.setBackground(shape(LOG_BG, 0, 12));
        scroll.addView(log);
        root.addView(scroll, lp(-1, 0, 1, dp(10)));
        root.setFocusableInTouchMode(true);   // or the log (selectable text) takes the first focus and the page opens at the bottom
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(BG);
        page.addView(root);
        setContentView(page);
        enable(true);
        pick(getPreferences(0).getBoolean(TEST_SEL, false));   // the picked channel outlives the app (Android 11-: allowing installs restarts it)
        refresh(false);
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(netBack);
        say("[진단 기록]은 차를 연결해 상태와 앱 기록만 읽어 공유할 파일을 만듭니다. 차에는 아무것도 바꾸지 않습니다.");
        say("[주행 기록]은 운전하는 동안 차 신호를 읽기만 해서 기록합니다(최대 60분). 연결해 두고 운전한 뒤 [기록 끝]을 누르면 공유 화면이 뜹니다.");
        File crash = Report.unseen(reportDir(), getPreferences(0).getLong("crash_seen", 0));
        if (crash != null) { getPreferences(0).edit().putLong("crash_seen", Report.when(crash)).apply(); askSend("오류 기록 있음"); }
        else answerNote();
    }

    // ---- 블루투스 업데이트 방법: short phrases, the phone app's own screen names, Korean / English by the phone's language ----
    private static boolean ko() { return java.util.Locale.getDefault().getLanguage().equals("ko"); }
    private void btGuide() {
        boolean k = ko();
        String[] st = k ? new String[]{
            "폰 앱 설치: 이 앱의 [i30 보조화면 설치] (정식 · 테스트 모두)",
            "차와 처음 연결: 폰 앱 [차에 연결] → 'i30' 고르기 → 차 화면에서 허용 → 차 설정 → 진단 → 폰 연결에서 이 폰 고르기",
            "와이파이에서 새 버전 다운로드: 폰 앱 설정 → 업데이트 → 차 대시보드 카드 [받기]",
            "차에 연결한 채 같은 카드 [차로 보내기] (끊기면 [다시 보내기])",
            "정차 중에 차가 한 번 물으면 설치"
        } : new String[]{
            "Install the phone app: [i30 보조화면 설치] in this app (Stable or Test)",
            "First link: phone app [Connect to car] → pick 'i30' → allow on the car → car Settings → Diagnostics → Phone link → pick this phone",
            "On Wi-Fi, get the new version: phone app Settings → Update → Car Dashboard card [Download]",
            "With the car linked, the same card: [Send to car] (cut off: [Send again])",
            "While parked, the car asks once, then installs"
        };
        String[] nt = k ? new String[]{"차 앱 v1.30.0 이상 필요", "끊기면 다시 눌러 이어 보내기", "서명과 버전을 확인한 파일만 설치"}
                        : new String[]{"Car app v1.30.0 or newer", "If it drops, press again to resume", "Only files with a checked signature and version install"};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView map = text(k ? "와이파이 ▶ 폰 앱 ═ 블루투스 ▶ 차 앱" : "Wi-Fi ▶ phone app ═ Bluetooth ▶ car app", 13, ACCENT, true);
        map.setGravity(Gravity.CENTER);
        map.setBackground(shape(CARD, 0, 10));
        map.setPadding(dp(8), dp(10), dp(8), dp(10));
        box.addView(map);
        for (int i = 0; i < st.length; i++) box.addView(text((i + 1) + ". " + st[i], 14, TEXT, false), lp(-1, -2, 0, dp(10)));
        for (String n : nt) box.addView(text("· " + n, 13, DIM, false), lp(-1, -2, 0, dp(6)));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new Win(this).setTitle(k ? "블루투스 업데이트 방법" : "Bluetooth update guide").setView(sv)
                .setPositiveButton(k ? "닫기" : "Close", null).show();
    }

    // ---- [기록 보내기] (Report: the same record shape, masking and form as the phone app's 문제 알리기) ----
    private File reportDir() { return new File(getFilesDir(), "report"); }
    private static String device() { return Report.device(Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT); }
    /** Shows the one line with [기록 보내기] (why: 오류 / 중단됨 / 오류 기록 있음). */
    private void askSend(String why) { runOnUiThread(() -> { sendText.setText(why); sendBtn.setText("기록 보내기"); sendBand.setVisibility(View.VISIBLE); }); }
    /** The same line while an answer has not been read (답변 도착 [보기]), unless it is up for an error. UI thread. */
    private void answerNote() {
        if (sendBand.getVisibility() == View.VISIBLE && sendBtn.getText().toString().equals("기록 보내기")) return;
        boolean any = Report.fresh(reportDir()) > 0;
        sendText.setText(t("답변 도착", "Answered"));
        sendBtn.setText(t("보기", "Open"));
        sendBand.setVisibility(any ? View.VISIBLE : View.GONE);
    }
    /** 보낸 신고 (owner 12-25): number, date and state, the newest first; a tap opens the answer, or the number to copy. */
    private void mine(LinearLayout l) {
        l.removeAllViews();
        List<Report.Sent> sent = Report.sent(reportDir(), System.currentTimeMillis());
        if (!sent.isEmpty()) l.addView(text(t("보낸 신고", "Sent reports"), 13, DIM, true), lp(-1, -2, 0, dp(8)));
        for (Report.Sent r : sent) {
            boolean fresh = r.state == Report.NEW;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), 0, dp(14), 0);
            row.setBackground(box(CARD, fresh ? ACCENT : 0, 12));
            row.addView(text(r.no + " · " + new java.text.SimpleDateFormat("MM-dd", java.util.Locale.US).format(new java.util.Date(r.at)), 14, TEXT, fresh), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(text(state(r.state) + "  ›", 14, fresh ? ACCENT : DIM, true));
            row.setOnClickListener(v -> {
                String[] w = Report.open(reportDir(), r.no);
                number(w == null ? state(r.state) : t("답변", "Answer"), r.no, w == null ? "" : "\n\n" + w[0] + "\n\n" + (!ko() && !w[2].isEmpty() ? w[2] : w[1]));
                mine(l); answerNote();
            });
            l.addView(row, lp(-1, dp(44), 0, dp(6)));
        }
    }
    /** Report's states, in its order, in the phone app's words. */
    private static String state(int s) {
        return ko() ? new String[]{"전송 대기", "전송 안 됨", "답변 대기", "답변 없음", "답변 도착", "답변 읽음", "전송 거부됨"}[s]
                : new String[]{"Queued", "Not sent", "No answer yet", "No answer", "Answered", "Answer read", "Refused"}[s];
    }
    /** A report's number with [번호 복사], and its answer as plain text. */
    private void number(String title, String no, String answer) {
        if (isFinishing()) return;
        new Win(this).setTitle(title).setMessage(t("신고 번호: ", "Report number: ") + no + answer).setPositiveButton(t("닫기", "Close"), null)
                .setNeutralButton(t("번호 복사", "Copy number"), (d, w) -> {
                    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("", no));
                    Win.toast(this, t("복사됨", "Copied"), false);
                }).show();
    }
    /** What goes is shown first (masked), a line of the user's own may be added. 보내기: the owner's form, kept and sent
     *  later when it does not go; 다른 방법: the share sheet (and 보내기 too while the form is not set). */
    private void report() {
        String no = Report.number(), text = Report.text("설치 앱", Flow.VERSION, device(), new String[]{"채널: " + (testSel ? "테스트" : "정식"),
                        "USB 호스트: " + (host() ? "있음" : "없음")},
                Report.crashText(reportDir()), "화면 기록", log.getText().toString());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(4), dp(20), 0);
        LinearLayout sent = new LinearLayout(this);
        sent.setOrientation(LinearLayout.VERTICAL);
        mine(sent);
        boolean came = Report.fresh(reportDir()) > 0;
        if (came) box.addView(sent);   // an answer not read yet: on top
        android.widget.EditText note = new android.widget.EditText(this);
        note.setHint("설명 (선택)");
        note.setSingleLine(true);
        box.addView(note);
        if (!came) box.addView(sent);
        TextView pre = text(Report.numberLine(no) + text, 11, DIM, false);
        pre.setTypeface(Typeface.MONOSPACE);
        box.addView(pre, lp(-1, -2, 0, dp(8)));
        ScrollView sv = new ScrollView(this);   // the list, the note and the record scroll as one, as in the phone app
        sv.addView(box);
        AlertDialog.Builder d = new Win(this).setTitle(t("문제 신고", "Report a problem")).setView(sv).setNegativeButton("닫기", null)
                .setPositiveButton("보내기", (x, w) -> send(note.getText().toString().trim(), no, text));
        if (Report.formReady()) d.setNeutralButton("다른 방법", (x, w) -> shareText(note.getText().toString().trim(), Report.numberLine(no) + text));
        d.show();
    }
    private void send(String note, String no, String text) {
        if (!Report.formReady()) { shareText(note, Report.numberLine(no) + text); return; }
        new Thread(() -> {
            int code = Report.send(reportDir(), Report.formUrl(), Report.body(Report.ENTRY, "설치 앱", Flow.VERSION, device(), note, no, text), no);
            runOnUiThread(() -> {
                number(code == 200 ? t("전송됨", "Sent") : Report.refused(code) ? t("전송 거부됨", "Refused") : t("저장됨 · 나중에 전송", "Saved · sent later"), no, "");
                sendBand.setVisibility(View.GONE);
                answerNote();
            });
        }).start();
    }
    private void shareText(String note, String text) {
        new Thread(() -> {
            try {
                File dir = new File(getFilesDir(), "diag");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
                File f = new File(dir, "i30pd_log_" + System.currentTimeMillis() / 1000 + ".txt");   // i30pd_log_: share() sends it as it is
                Report.write(f, (note.isEmpty() ? "" : "설명: " + Report.mask(note) + "\n") + text);
                share(f);
            } catch (IOException e) { say("기록 저장 실패: " + e.getMessage()); }
        }).start();
    }

    /** A channel card: title (● when picked), one line under it; a tap picks it. */
    private LinearLayout card(TextView title, String desc, boolean test) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        c.addView(title);
        c.addView(text(desc, 12, DIM, false));
        c.setOnClickListener(v -> { if (!busy) pick(test); });
        return c;
    }
    /** Picks a channel: the cards' looks and titles, and the notes line. */
    private void pick(boolean test) {
        if (test != getPreferences(0).getBoolean(TEST_SEL, false)) getPreferences(0).edit().putBoolean(TEST_SEL, test).apply();
        testSel = test;
        String[] s = rel[0], t = rel[1];
        stableTitle.setText((test ? "○ " : "● ") + "정식 (권장)" + (s == null ? "" : " " + s[0]));
        testTitle.setText((test ? "● " : "○ ") + "테스트" + (t == null ? "" : " · " + t[0]));
        stableCard.setBackground(box(test ? CARD_OFF : CARD, test ? CARD_OFF : ACCENT, 14));
        testCard.setBackground(box(test ? CARD : CARD_OFF, test ? ACCENT : CARD_OFF, 14));
        stableTitle.setTextColor(test ? TEXT : ACCENT);
        testTitle.setTextColor(test ? ACCENT : TEXT);
        showNotes();
    }

    private TextView netBand;
    private boolean again;   // UI thread only: the network came back while a refresh was under way
    private final Runnable poll = () -> refresh(false);
    /** The band on top (why: Flow.netText), or none. While it is up, asked again every 30 s: GitHub can come back with no change of network. */
    private void showNet(String why) {
        netBand.removeCallbacks(poll);
        netBand.setVisibility(why == null ? View.GONE : View.VISIBLE);
        if (why == null) return;
        netBand.setText(why);
        netBand.postDelayed(poll, 30_000);
    }
    private final ConnectivityManager.NetworkCallback netBack = new ConnectivityManager.NetworkCallback() {
        private boolean valid;
        private void back() { runOnUiThread(() -> { if (fetching) again = true; else if (netBand.getVisibility() == View.VISIBLE) refresh(false); }); }
        @Override public void onAvailable(Network n) { valid = false; back(); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) {
            boolean v = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            if (v && !valid) back();
            valid = v;
        }
        @Override public void onLost(Network n) { runOnUiThread(() -> showNet(Flow.netText(false))); }
    };
    @Override protected void onDestroy() {
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(netBack);
        netBand.removeCallbacks(poll);
        super.onDestroy();
    }
    /** Android's own check of this network. False on some VPNs and carriers with working internet: only for the words after a request failed. */
    @Override public boolean online() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network n = cm.getActiveNetwork();
        NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    /** "인터넷 연결 안 됨" over "Wi-Fi나 데이터 확인", with [다시 시도]. */
    private AlertDialog.Builder netWin(String why, String more, Runnable retry) {
        String[] w = why.split(" · ", 2);
        return new Win(this).setTitle(w[0]).setMessage(w[1] + more).setPositiveButton(t("다시 시도", "Retry"), (d, x) -> retry.run());
    }
    @Override public int offline(String why, String kept) {
        CountDownLatch done = new CountDownLatch(1);
        int[] a = {0};
        runOnUiThread(() -> {
            showNet(why);
            AlertDialog.Builder b = netWin(why, kept == null ? "" : t("\n받은 파일: ", "\nSaved file: ") + kept, () -> { a[0] = Flow.RETRY; done.countDown(); })
                    .setCancelable(false).setNegativeButton(t("닫기", "Close"), (d, w) -> done.countDown());
            if (kept != null) b.setNeutralButton(t("받은 파일", "Saved file"), (d, w) -> { a[0] = Flow.KEPT; done.countDown(); });
            b.show();
        });
        try { done.await(); } catch (InterruptedException e) { return 0; }
        return a[0];
    }

    private boolean fetching;   // UI thread only
    private long fetchedAt;
    private String updBranch, updVer;   // UI thread only: the newer phone installer to update to, or null
    /** Asks GitHub again what each channel installs now (and whether this app has a newer version). user: 새로고침 was pressed, so the
     *  log says what came back. A few small requests; the button waits while one is under way. */
    private void refresh(boolean user) {
        if (fetching) return;
        fetching = true;
        again = false;
        on(refreshBtn, false);
        if (user || netBand.getVisibility() != View.VISIBLE) notes.setText("버전 정보 불러오는 중...");
        new Thread(() -> {
            String[][] r = new String[2][];
            String[] v = new String[2];
            boolean net = true;   // every request failed on the network (not an HTTP error, such as GitHub's limit for one address)
            for (int i = 0; i < 2; i++) try { r[i] = Flow.release(i == 1, 4); net = false; }
                catch (IOException e) { net &= Flow.net(e); if (net && !online()) break; }   // no internet: the next one would only wait for the same
            if (!net || online()) { v = Flow.newerVersions(); net &= v[0] == null && v[1] == null; }
            String[] s = r[0], t = r[1], ver = v;
            String lost = net ? Flow.netText(online()) : null;
            String branch = Flow.pick(v[0], v[1], Flow.VERSION);
            // a report kept for later goes now that the network answers, quietly
            if ((s != null || t != null) && Report.formReady() && Report.waiting(reportDir()) > 0) Report.flush(reportDir(), Report.formUrl());
            if ((s != null || t != null) && Report.due(reportDir(), System.currentTimeMillis())) Report.look(reportDir(), Report.ANSWERS, System.currentTimeMillis());
            runOnUiThread(() -> {
                fetching = false;
                answerNote();
                showNet(lost);
                fetchedAt = android.os.SystemClock.elapsedRealtime();
                on(refreshBtn, true);
                if (s != null) rel[0] = s;
                if (t != null) rel[1] = t;
                pick(testSel);
                if (user) say(s == null && t == null ? "\n" + (lost != null ? lost : "버전 정보를 불러오지 못했습니다 · 잠시 뒤 다시")
                        : "\n버전 정보를 새로 불러왔습니다: 정식 " + (s == null ? "(불러오기 실패)" : s[0]) + " · 테스트 " + (t == null ? "(불러오기 실패)" : t[0]));
                if (branch != null) {
                    updBranch = branch;
                    updVer = ver[branch.equals("main") ? 0 : 1];
                    bandText.setText("새 설치 앱 " + updVer + (branch.equals("main") ? "" : " (테스트)"));
                    band.setVisibility(View.VISIBLE);
                }
                if (again && lost != null) refresh(false);
            });
        }).start();
    }
    /** Back in the app after a while (the phone was put away between car visits): look again without being asked. */
    @Override protected void onResume() {
        super.onResume();
        if (fetchedAt > 0 && (netBand.getVisibility() == View.VISIBLE || android.os.SystemClock.elapsedRealtime() - fetchedAt > 5 * 60_000)) refresh(false);
        // back from the 허용 screen: [i30 보조화면 설치] goes on by itself once it is on (after a restart too: Android 11- kills
        // this app when the switch changes); still off, a line in the log
        if (getPreferences(0).getBoolean(PHONE_PENDING, false)) {
            getPreferences(0).edit().putBoolean(PHONE_PENDING, false).apply();
            if (getPackageManager().canRequestPackageInstalls()) phoneInstall();
            else say("설치 허용 꺼져 있음 · [i30 보조화면 설치] 다시");
        }
    }

    static final String TEST_SEL = "test_sel", PHONE_PENDING = "phone_pending";
    /** Installs from this app need the phone's own switch once. Its name differs from phone to phone, so the note names no
     *  setting: a short box first, then the settings screen. phone: [i30 보조화면 설치] goes on when back (onResume). */
    private void askAllow(boolean phone) {
        String next = phone ? "돌아오면 이어서 설치" : "돌아와서 [업데이트] 다시";
        say("설치 허용 필요 · 허용 켜기 → " + next);
        runOnUiThread(() -> {
            if (isFinishing()) return;
            new Win(this).setTitle("설치 허용 필요").setMessage("다음 화면에서 허용 켜기\n" + next)
                    .setPositiveButton("설정 열기", (d, w) -> {
                        if (phone) getPreferences(0).edit().putBoolean(PHONE_PENDING, true).apply();
                        startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                    }).setNegativeButton("닫기", null).show();
        });
    }

    /** [업데이트]: downloads the newer phone installer, checks it really is newer and ours, and opens the system installer on it.
     *  The phone asks once to allow installs from this app; the last 설치 tap is always the user's. */
    private void update() {
        if (busy || updBranch == null) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            askAllow(false);
            return;
        }
        String branch = updBranch, ver = updVer;
        enable(false);
        cancel.set(false);
        log.setText("");
        new Thread(() -> {
            try {
                say("■ 설치 앱 업데이트: " + ver + (branch.equals("main") ? " (정식)" : " (테스트)"));
                File dir = new File(getFilesDir(), "update");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
                File apk = new File(dir, "i30pd-installer-android.apk"), part = new File(dir, apk.getName() + ".part");
                Flow.download(Flow.apkUrl(branch), part, this);
                Files.move(part.toPath(), apk.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                PackageManager pm = getPackageManager();
                PackageInfo got = pm.getPackageArchiveInfo(apk.getPath(), 0);
                long mine = pm.getPackageInfo(getPackageName(), 0).versionCode;   // not getLongVersionCode(): Android 9+, and this app runs from 8.0
                if (got == null || !getPackageName().equals(got.packageName)) throw new Flow.Stop("다운로드한 파일이 이 설치 앱이 아닙니다.");
                // the source says newer, but the release may still carry the old APK for a few minutes
                if (got.versionCode <= mine) throw new Flow.Stop("아직 새 APK가 올라오지 않았습니다 (다운로드된 버전 " + got.versionName + "). 잠시 뒤 다시 눌러 보세요.");
                say(got.versionName + " 확인. 뜨는 설치 화면에서 [업데이트](또는 [설치])를 누르세요. 끝나면 앱을 다시 여세요.");
                Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(DiagProvider.uri(apk), "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(i));
            } catch (Flow.NoNet e) {
                say("\n" + e.getMessage());
                runOnUiThread(() -> { showNet(e.getMessage()); if (!isFinishing()) netWin(e.getMessage(), "", this::update).setNegativeButton(t("닫기", "Close"), null).show(); });
            } catch (Flow.Stop e) {
                say("\n" + e.getMessage());
            } catch (Exception e) {
                say("\n업데이트 오류: " + e + "\n" + Flow.RELEASES + " 에서 i30pd-installer-android.apk를 직접 다운로드할 수도 있습니다.");
                askSend("업데이트 오류");
            }
            runOnUiThread(() -> enable(true));
        }).start();
    }

    private LinearLayout phoneRow;
    private TextView phoneBtn;
    /** [폰 앱 설치]: phone.json → installed vs. offered → the APK, sha256 checked → the system installer. A failure: short line + 재시도. */
    private void phoneInstall() {
        if (busy) return;
        boolean test = testSel;
        enable(false);
        cancel.set(false);
        log.setText("");
        new Thread(() -> {
            String err = null;
            try {
                say("■ i30 보조화면" + (test ? " (테스트)" : ""));
                long code = -1; String name = null;
                try { PackageInfo p = getPackageManager().getPackageInfo(Flow.PHONE_PKG, 0); code = p.versionCode; name = p.versionName; }
                catch (PackageManager.NameNotFoundException ignored) { /* not installed */ }
                File apk = Flow.phoneApp(Flow.phoneBase(test), code, name, getFilesDir(), this);
                if (apk != null && !getPackageManager().canRequestPackageInstalls()) {
                    askAllow(true);
                } else if (apk != null) {
                    say("확인됨 · 설치 화면에서 [설치]");
                    Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(DiagProvider.uri(apk), "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    runOnUiThread(() -> startActivity(i));
                }
            } catch (Flow.Stop e) {
                err = e.getMessage();
            } catch (Exception e) {
                err = "오류: " + e;
                askSend("i30 보조화면 설치 오류");
            }
            String m = err;
            if (m != null) say(m);
            runOnUiThread(() -> {
                enable(true);
                if (m != null && !isFinishing()) new Win(this).setTitle("i30 보조화면").setMessage(m)
                        .setPositiveButton(t("다시 시도", "Retry"), (d, w) -> phoneInstall()).setNegativeButton("닫기", null).show();
            });
        }).start();
    }

    private TextView notes;
    private final String[][] rel = new String[2][];
    /** One line under the channel cards; the notes themselves open in notesDialog(). */
    private void showNotes() {
        notes.setText(rel[testSel ? 1 : 0] == null ? "버전 정보 없음 · 눌러서 전체 설명 주소 보기"
                : "▸ 이번 버전에 들어 있는 것 보기");
    }
    /** The selected channel's notes summary and the link to the full notes, scrollable on its own. */
    private void notesDialog() {
        boolean t = testSel;String[] r = rel[t ? 1 : 0];
        String url = Flow.RELEASES + (t ? "/tag/test" : "/latest");
        TextView body = text((r == null ? "버전 정보 없음" : r[1]) + "\n\n전체 설명: " + url, 15, TEXT, false);
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        body.setLinkTextColor(ACCENT);
        android.text.util.Linkify.addLinks(body, android.text.util.Linkify.WEB_URLS);
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        new Win(this).setTitle((t ? "테스트" : "정식") + (r == null ? "" : " " + r[0]))
                .setView(sv).setPositiveButton("닫기", null).show();
    }

    /** A flat rounded button, sharing the row equally; an outlined one (stroke) is drawn as a plain face (B). */
    private TextView button(LinearLayout row, String label, int fill, int color, int stroke, View.OnClickListener l) {
        TextView b = text(label, 14, color, false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(box(stroke != 0 ? FACE : fill, 0, 12));   // B: a face, no outline (the label keeps its colour)
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) p.leftMargin = dp(6);
        row.addView(b, p);
        return b;
    }
    private static void on(View v, boolean e) { v.setEnabled(e); v.setAlpha(e ? 1f : 0.4f); }

    private void start(Flow.Mode mode) {
        enable(false);
        cancel.set(false);
        recording = mode == Flow.Mode.RECORD;
        cancelBtn.setText(recording ? "기록 끝" : "취소");
        log.setText("");
        boolean test = testSel;
        String base = Flow.base(test);
        String want = rel[test ? 1 : 0] == null ? null : rel[test ? 1 : 0][0];
        if (mode == Flow.Mode.INSTALL) { String[] r = rel[test ? 1 : 0];
            say((test ? "버전: 테스트 (실차 검증 전)" : "버전: 정식") + (r == null ? "" : " " + r[0])); }
        new Thread(() -> {
            try {
                if (recording) extractDump();
                File diag = Flow.run(base, want, mode, getFilesDir(), this, this);
                if (diag != null) share(diag);
                if (mode == Flow.Mode.INSTALL) say("\ni30 보조화면도 설치? → [i30 보조화면 설치]");
            } catch (Exception e) {
                if (cancel.get()) say("\n취소했습니다. 설치 중이었다면 차에서는 그 단계가 끝날 수 있습니다. 다시 실행하면 이어서 맞춥니다.");
                else if (Flow.NOT_INSTALLED.equals(e.getMessage())) say("\n" + e.getMessage());   // nothing broke: no "send the log"
                else if (e instanceof Flow.NoNet) say("\n중단: " + e.getMessage());   // [다시 시도] was offered
                else if (e instanceof Flow.Stop) { say("\n중단: " + e.getMessage() + "\n[기록 보내기]로 이 화면의 기록을 보낼 수 있습니다."); askSend("중단됨"); }
                else { say("\n오류: " + e + "\n[기록 보내기]로 이 화면의 기록을 보내 알려 주세요."); askSend("오류"); }
            }
            waiting(null);
            runOnUiThread(() -> enable(true));
        }).start();
    }

    /** While a run is under way the back key only puts the app behind: finishing the screen left the run going with
     *  nothing to show it (an empty screen on return, and its next question had no window to open in). */
    @Override public void onBackPressed() { if (busy) moveTaskToBack(true); else super.onBackPressed(); }

    /** on: idle (everything but 취소); off: a run is under way (only 취소). */
    private void enable(boolean on) {
        busy = !on;
        for (View v : new View[]{installBtn, removeBtn, launchBtn, diagBtn, recordBtn, updateBtn, phoneBtn, stableCard, testCard}) on(v, on);
        on(cancelBtn, !on);
        if (on) cancelBtn.setText("취소");
    }

    /** build.sh puts hscandump.jar into the APK at assets/; Flow pushes it to the car from files/. */
    private void extractDump() throws IOException {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(getApplicationInfo().sourceDir)) {
            java.util.zip.ZipEntry e = z.getEntry("assets/hscandump.jar");
            if (e == null) return;   // Flow says what is missing
            try (java.io.InputStream in = z.getInputStream(e)) {
                Files.copy(in, new File(getFilesDir(), "hscandump.jar").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    @Override public boolean cancelled() { return cancel.get(); }

    @Override public void waiting(String label) {
        runOnUiThread(() -> {
            waitLine.removeCallbacks(tick);
            waitLabel = label;
            waitStart = android.os.SystemClock.elapsedRealtime();
            if (label != null) waitLine.setVisibility(android.view.View.VISIBLE);
            tick.run();
        });
    }

    /** The on-screen log, masked, after the given head (a diagnostics file's text, or nothing). */
    private File save(String prefix, String head) throws IOException {
        CountDownLatch read = new CountDownLatch(1);
        String[] screen = new String[1];
        runOnUiThread(() -> { screen[0] = log.getText().toString(); read.countDown(); });
        try { read.await(); } catch (InterruptedException e) { throw new IOException(e); }
        File dir = new File(getFilesDir(), "diag");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("저장 폴더를 만들지 못했습니다");
        File f = new File(dir, prefix + System.currentTimeMillis() / 1000 + ".txt");
        Files.write(f.toPath(), (head + "\n[이 폰 화면 기록]\n" + Flow.mask(screen[0])).getBytes(StandardCharsets.UTF_8));
        return f;
    }

    /** The system share sheet with the file attached; the user picks the app and the person. */
    private void share(File f) throws IOException {
        boolean zip = f.getName().endsWith(".zip");   // a drive recording goes as it is
        if (!zip && !f.getName().startsWith("i30pd_log_")) {   // a diagnostics file: add this run's screen to it
            File merged = save("i30pd_diag_", new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (!f.delete()) f.deleteOnExit();
            f = merged;
        }
        android.net.Uri uri = DiagProvider.uri(f);
        Intent send = new Intent(Intent.ACTION_SEND).setType(zip ? "application/zip" : "text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "i30 PD 대시보드 기록")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("", uri));   // the chooser passes the read grant on only through ClipData
        say(zip ? "\n공유 화면에서 보낼 앱을 고르세요. 오르막에서 멈춘 곳 등 기억나는 것을 같이 적어 주면 찾기 쉽습니다."
                : "\n공유 화면에서 보낼 앱을 고르세요. 증상(언제, 어떤 화면에서, 무엇이)도 같이 알려 주세요.");
        runOnUiThread(() -> startActivity(Intent.createChooser(send, "공유").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
    }

    @Override public void progress(String label, int pct) {
        runOnUiThread(() -> {
            int v = label == null ? View.GONE : View.VISIBLE;
            barLabel.setVisibility(v); bar.setVisibility(v);
            if (label == null) return;
            bar.setIndeterminate(pct < 0);
            if (pct >= 0) bar.setProgress(pct);
            barLabel.setText(pct < 0 ? label + " …" : label + "  " + pct + "%");
        });
    }

    @Override public void say(String m) {
        runOnUiThread(() -> {
            log.append(m + "\n");
            scroll.post(() -> scroll.scrollTo(0, log.getHeight()));   // not fullScroll: it moves the focus, and the page would jump to the log
        });
    }

    @Override public boolean host() { return getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST); }

    @Override public boolean ask(String q) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean yes = new AtomicBoolean();
        runOnUiThread(() -> new Win(this).setMessage(q).setCancelable(false)
                .setPositiveButton("예", (d, w) -> { yes.set(true); done.countDown(); })
                .setNegativeButton("아니오", (d, w) -> done.countDown()).show());
        try { done.await(); } catch (InterruptedException e) { return false; }
        say(q + " → " + (yes.get() ? "예" : "아니오"));
        return yes.get();
    }

    /** Waits up to 3 minutes for an adb USB interface (class ff/42/01), asks for USB permission, and opens it. */
    @Override public Adb.Transport waitCar(Flow.Ui ui) throws Exception {
        ui.say("\n■ 차 연결");
        ui.waiting("차 연결을 기다리는 중 (최대 3분)");
        try { return findCar(ui); } finally { ui.waiting(null); }
    }

    private static String t(String ko, String en) { return ko() ? ko : en; }
    /** The USB permission prompt's answer (com.i30.installer.USB): 0 none yet, 1 allowed, -1 refused. */
    private volatile int usbAnswer;

    /** Every second: the phone's USB device list (written to the log each time it changes, so a report shows whether the phone saw
     *  anything at all: no device = the phone is not host or the car port is not in device mode; a device without the adb interface =
     *  USB debugging off), the permission prompt again after a refusal, and on timeout a short checklist for what was (not) seen. */
    private Adb.Transport findCar(Flow.Ui ui) throws Exception {
        UsbManager usb = (UsbManager) getSystemService(Context.USB_SERVICE);
        android.content.BroadcastReceiver rcv = new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { usbAnswer = i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) ? 1 : -1; }
        };
        registerReceiver(rcv, new android.content.IntentFilter("com.i30.installer.USB"), Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_NOT_EXPORTED : 0);
        usbAnswer = 0;
        String last = null;
        boolean anyDevice = false, anyAdb = false, asked = false;
        try {
            for (int s = 0; s < 180; s++) {
                if (cancel.get()) throw new Flow.Stop("취소했습니다.");
                java.util.Collection<UsbDevice> list = usb.getDeviceList().values();
                String seen = usbList(usb, list);
                if (!seen.equals(last)) ui.say(t("USB 장치: ", "USB devices: ") + seen);
                last = seen;
                for (UsbDevice d : list) {
                    anyDevice = true;
                    UsbInterface intf = adbInterface(d);
                    if (intf == null) continue;
                    anyAdb = true;
                    if (!usb.hasPermission(d)) {
                        if (!asked || usbAnswer < 0) {   // first time, or the last prompt was refused or dismissed: ask again
                            ui.say(asked ? t("→ USB 허용 거부됨 · 다시 물음", "→ USB access refused · asking again")
                                    : t("→ 폰 화면에 USB 접근 허용 창이 뜨면 [확인]을 누르세요.", "→ When the phone asks for USB access, tap OK."));
                            usbAnswer = 0;
                            Intent i = new Intent("com.i30.installer.USB").setPackage(getPackageName());
                            usb.requestPermission(d, PendingIntent.getBroadcast(this, 0, i, Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0));   // FLAG_MUTABLE: the system adds the result
                            asked = true;
                        }
                        continue;
                    }
                    UsbDeviceConnection c = usb.openDevice(d);
                    if (c == null || !c.claimInterface(intf, true)) { if (c != null) c.close(); throw new Flow.Stop("USB 장치를 열지 못했습니다. 케이블을 다시 꽂고 다시 실행하세요."); }   // closed: the next run can open it again
                    ui.say(String.format("USB 장치 찾음: %04x:%04x", d.getVendorId(), d.getProductId()));
                    return new UsbLink(c, intf, cancel);
                }
                if (s == 20) ui.say(anyAdb ? t("→ USB 접근 허용 대기 · 폰 화면 확인", "→ Waiting for USB access · check the phone screen")
                        : anyDevice ? t("→ USB 장치는 보이나 adb 없음 · 차 Factory Test 다시", "→ A USB device but no adb · redo Factory Test on the car")
                        : t("→ 아직 안 보입니다 · Factory Test · OTG 어댑터 · 케이블 확인", "→ Nothing yet · check Factory Test, OTG adapter, cable"));
                Thread.sleep(1000);
            }
        } finally { unregisterReceiver(rcv); }
        String m = notFound(anyDevice, anyAdb);
        // the log box shows only its last lines under all the buttons: the checklist also as a window
        runOnUiThread(() -> { if (!isFinishing()) new Win(this).setMessage(m)
                .setPositiveButton(t("닫기", "Close"), null).setNeutralButton("기록 보내기", (d, w) -> report()).show(); });
        throw new Flow.Stop(m);
    }

    /** The timeout screen: what the phone saw, then a short checklist (the Samsung lines: One UI blocks USB while locked, and Auto
     *  Blocker's maximum restrictions block USB connections — from Samsung's pages, not tried on a car). */
    static String notFound(boolean anyDevice, boolean anyAdb) {
        String head = anyAdb ? t("3분 안에 연결 못 함 · USB 접근 허용 안 됨", "Not connected in 3 min · USB access not allowed")
                : anyDevice ? t("3분 안에 차를 찾지 못함 · USB 장치는 보이나 adb 꺼짐", "Car not found in 3 min · a USB device, but adb off")
                : t("3분 안에 차를 찾지 못함 · 폰에 USB 장치 없음", "Car not found in 3 min · no USB device on the phone");
        return head + "\n" + t("확인:", "Check:") + "\n" + String.join("\n", ko() ? new String[]{
                "· 차: Factory Test  0A 01 → 65 01 → 0A 02  다시 (띄어쓰기까지, SEND 뒤 칸은 직접 지움, 자판의 확인은 누르지 않음)",
                "· 폰 쪽 OTG 어댑터(USB-C 수 → USB-A 암) + 데이터 되는 A-A 케이블",
                "· 차 USB 포트의 CarPlay 케이블 · 동글 빼고 그 자리에",
                "· 폰 잠금 풀고 화면 켜 둠",
                "· 삼성: 설정 → 보안 및 개인정보 보호 → 자동 차단 끔",
                "· 폰 설정에 OTG 켜기가 있으면 켬",
                "· 케이블 뽑았다 다시 꽂고 [설치] 다시"
        } : new String[]{
                "· Car: Factory Test  0A 01 → 65 01 → 0A 02  again (spaces too; clear the box yourself after SEND, do not press the keyboard's OK)",
                "· Phone side: OTG adapter (USB-C male → USB-A female) + an A-A data cable",
                "· Car USB port: unplug the CarPlay cable or dongle, use that port",
                "· Phone unlocked, screen on",
                "· Samsung: Settings → Security and privacy → Auto Blocker off",
                "· OTG switch in the phone's settings, if it has one: on",
                "· Unplug and replug the cable, then [설치] again"});
    }

    /** "없음", or each device: vid:pid, its interfaces class/subclass/protocol (adb = ff/42/01), allowed or not. */
    private static String usbList(UsbManager usb, java.util.Collection<UsbDevice> list) {
        if (list.isEmpty()) return t("없음", "none");
        StringBuilder b = new StringBuilder();
        for (UsbDevice d : list) {
            b.append(b.length() == 0 ? "" : " · ").append(String.format("%04x:%04x [", d.getVendorId(), d.getProductId()));
            for (int i = 0; i < d.getInterfaceCount(); i++) {
                UsbInterface f = d.getInterface(i);
                b.append(i == 0 ? "" : " ").append(String.format("%02x/%02x/%02x", f.getInterfaceClass(), f.getInterfaceSubclass(), f.getInterfaceProtocol()));
            }
            b.append("] ").append(adbInterface(d) != null ? "adb " : "").append(usb.hasPermission(d) ? t("허용", "allowed") : t("허용 전", "not allowed"));
        }
        return b.toString();
    }

    private static UsbInterface adbInterface(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface f = d.getInterface(i);
            if (f.getInterfaceClass() == 0xff && f.getInterfaceSubclass() == 0x42 && f.getInterfaceProtocol() == 1) return f;
        }
        return null;
    }

    /** Bulk endpoints of the adb interface. bulkTransfer with an offset is API 18, so this copies through a buffer. */
    private static final class UsbLink implements Adb.Transport {
        private final UsbDeviceConnection c;
        private final UsbInterface intf;
        private UsbEndpoint in, out;
        private final byte[] buf = new byte[16 * 1024];
        private final AtomicBoolean cancel;   // [취소]: the next read or write fails, which ends any adb wait

        UsbLink(UsbDeviceConnection c, UsbInterface intf, AtomicBoolean cancel) {
            this.c = c;
            this.intf = intf;
            this.cancel = cancel;
            for (int i = 0; i < intf.getEndpointCount(); i++) {
                UsbEndpoint e = intf.getEndpoint(i);
                if (e.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
                if (e.getDirection() == UsbConstants.USB_DIR_IN) in = e; else out = e;
            }
        }

        @Override public void write(byte[] b, int off, int len) throws IOException {
            while (len > 0) {
                if (cancel.get()) throw new IOException("취소했습니다");
                int n = Math.min(len, buf.length);
                System.arraycopy(b, off, buf, 0, n);
                int w = c.bulkTransfer(out, buf, n, 5000);
                if (w <= 0) throw new IOException("USB 쓰기 실패 (연결이 끊겼을 수 있습니다)");
                off += w;
                len -= w;
            }
        }

        @Override public int read(byte[] b, int off, int len, int timeoutMs) throws IOException {
            if (cancel.get()) throw new IOException("취소했습니다");
            int n = c.bulkTransfer(in, buf, Math.min(len, buf.length), Math.min(timeoutMs, 1000));
            if (n <= 0) return 0;
            System.arraycopy(buf, 0, b, off, n);
            return n;
        }

        @Override public void close() { c.releaseInterface(intf); c.close(); }
    }
}
