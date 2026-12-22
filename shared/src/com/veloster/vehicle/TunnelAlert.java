package com.veloster.vehicle;

/**
 * 터널 내기 알림 (item 291, owner 12-16): the PD head unit cannot switch the climate to recirculation (no stock path:
 * i30pd_port/logs/2026-12-16/climate_path.md), so the dashboard says it: "터널 · 내기 전환" about NEAR_M before a tunnel,
 * "외기 복귀" EXIT_M after leaving it. Nothing for a tunnel shorter than SHORT_M (when its length is known), below MIN_KMH,
 * or with 앞유리 성에 (FRONT) on: that mode wants outside air.
 *
 * Sources: the ADAS horizon (RoadAhead.tunnel, navigation patch v2: distance, length, inside) and the stock navigation's
 * own broadcast com.mnsoft.navi.notify.tunnel.enter_state (boolean "state", no patch, sent as the car enters: 12-08
 * on the car). Without the patch the alert comes at the tunnel's mouth. Neither is checked against a real tunnel yet:
 * every decision is one log line (update returns it) to compare after a drive.
 *
 * Pure Java (host-tested): fed by VehicleDash.engineMain (main thread), read by the header chip and the floating window.
 */
public final class TunnelAlert {
    public static final int NONE = 0, ENTER = 1, EXIT = 2;
    public static final float NEAR_M = 300, SHORT_M = 200, EXIT_M = 100, MIN_KMH = 20;
    public static final long ENTER_SHOW_MS = 5000, EXIT_SHOW_MS = 4000, EXIT_WAIT_MS = 6000, LOST_MS = 20000, STOCK_MAX_MS = 15 * 60000L;
    // ponytail: owner 12-16 보류, 헤드유닛이 공조를 못 바꿈. false면 처리 · 상단 바 칩 · 플로팅 칸 · 설정 줄 모두 없음 (코드 · 시험은 남김)
    public static final boolean ENABLED = false;
    /** 설정 → 화면 옵션 → 터널 내기 알림 (tunnel_alert, default on). */
    public static volatile boolean on = true;
    private static final TunnelAlert SHARED = new TunnelAlert();
    public static TunnelAlert shared() { return SHARED; }

    private static final int IDLE = 0, WARNED = 1, SKIPPED = 2, INSIDE = 3, OUT = 4;
    private int phase = IDLE;
    private boolean warned, seen, slowNoted, stockIn;
    private long stockAt, lostAt, outAt, lastAt;
    private float outM;
    private volatile int kind;
    private volatile long until;
    private final StringBuilder log = new StringBuilder();

    /** What to show now: ENTER, EXIT or NONE. */
    public int shown(long now) { return on && now < until ? kind : NONE; }

    /** The stock navigation's enter_state broadcast (main thread). */
    public synchronized void stock(boolean in, long now) {
        stockIn = in; stockAt = now;
        note("stock state " + in);
    }

    /**
     * One engine state. seg: RoadAhead.tunnel's {start m, length m, inside} or null without a live horizon; kmh NaN unknown.
     * Returns the decisions made (one log line, "TUNNEL ..." parts joined by "; ") or null.
     */
    public synchronized String update(long now, float kmh, boolean defrost, int[] seg) {
        if (stockIn && now - stockAt > STOCK_MAX_MS) stockIn = false;   // an exit broadcast that never came
        boolean segIn = seg != null && seg[2] == 1, inside = segIn || stockIn && (seg == null || segIn || stockFresh(now));
        int start = seg == null ? -1 : seg[0], len = seg == null ? -1 : seg[1];
        float dt = lastAt == 0 || now < lastAt ? 0 : Math.min(2, (now - lastAt) / 1000f);
        lastAt = now;
        String src = segIn ? "seg" : "stock";
        switch (phase) {
            case IDLE:
                if (inside) {   // no approach seen (no patch, or the horizon came late): at the mouth
                    String why = skip(-1, kmh, defrost);
                    warned = why == null;
                    if (warned) show(ENTER, ENTER_SHOW_MS, now);
                    note("enter src " + src + ", " + speed(kmh) + ", " + (warned ? "alert" : "skip " + why));
                    phase = INSIDE;
                } else if (start >= 0) {
                    if (!seen) { seen = true; note("seen " + start + " m ahead, length " + length(len)); }
                    if (start <= NEAR_M) {
                        String why = skip(len, kmh, defrost);
                        if ("slow".equals(why)) { if (!slowNoted) { slowNoted = true; note("ahead " + start + " m, " + speed(kmh) + ": wait (slow)"); } break; }
                        warned = why == null;
                        if (warned) show(ENTER, ENTER_SHOW_MS, now);
                        note("ahead " + start + " m, length " + length(len) + ", " + speed(kmh) + ": " + (warned ? "alert" : "skip " + why));
                        phase = warned ? WARNED : SKIPPED; lostAt = 0;
                    }
                } else seen = false;
                break;
            case WARNED: case SKIPPED:
                if (inside) { note("enter src " + src + ", " + speed(kmh) + (warned ? "" : " (not alerted)")); phase = INSIDE; break; }
                if (start >= 0 && start <= NEAR_M + 100) { lostAt = 0; break; }
                if (lostAt == 0) lostAt = now;
                else if (now - lostAt > LOST_MS) { note("lost (no tunnel ahead " + LOST_MS / 1000 + " s)"); reset(); }
                break;
            case INSIDE:
                if (!inside) { phase = OUT; outM = 0; outAt = now; }
                break;
            case OUT:
                if (inside) { phase = INSIDE; break; }   // a gap inside one tunnel, or the next one right after
                if (!Float.isNaN(kmh)) outM += kmh / 3.6f * dt;
                if (start >= 0 && start <= NEAR_M && warned) {   // the next tunnel close: stay on recirculation
                    note("exit, next tunnel " + start + " m: kept");
                    phase = WARNED; lostAt = 0; break;
                }
                if (outM >= EXIT_M || now - outAt >= EXIT_WAIT_MS) {
                    String what = !warned ? "skip (not alerted)" : defrost ? "skip defrost" : "alert";
                    if ("alert".equals(what)) show(EXIT, EXIT_SHOW_MS, now);
                    note("exit after " + Math.round(outM) + " m / " + (now - outAt) / 1000 + " s, " + speed(kmh) + ": " + what);
                    reset();
                }
                break;
            default: break;
        }
        if (log.length() == 0) return null;
        String out = log.toString(); log.setLength(0); return out;
    }

    private boolean stockFresh(long now) { return now - stockAt < LOST_MS; }

    /** Why not to alert ("short", "defrost", "slow") or null to alert. */
    private static String skip(int len, float kmh, boolean defrost) {
        if (len >= 0 && len < SHORT_M) return "short";
        if (defrost) return "defrost";
        if (Float.isNaN(kmh) || kmh < MIN_KMH) return "slow";
        return null;
    }

    /** Shows k for ms (also the previews' way in). */
    public void show(int k, long ms, long now) { kind = k; until = now + ms; }

    private void reset() { phase = IDLE; warned = false; seen = false; slowNoted = false; lostAt = 0; outM = 0; }

    private void note(String s) { log.append(log.length() == 0 ? "TUNNEL " : "; TUNNEL ").append(s); }

    private static String length(int len) { return len < 0 ? "?" : len + " m"; }

    private static String speed(float kmh) { return Float.isNaN(kmh) ? "? km/h" : Math.round(kmh) + " km/h"; }
}
