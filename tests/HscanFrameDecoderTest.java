package com.veloster.dashboard;

/** Synthetic framing tests only; no private vehicle capture is required. */
public final class HscanFrameDecoderTest {
    static int checks;
    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    static void checksum(byte[] b) {
        b[263] = 0;
        for (int i = 0; i < 263; i++) b[263] ^= b[i];
    }
    static byte[] frame(int function, byte[] value) {
        byte[] b = new byte[264];
        int[] header = {255, 11, 142, 1, 139, 199, 1, 0, 199, 1, 0};
        for (int i = 0; i < header.length; i++) b[i] = (byte) header[i];
        b[11] = (byte) function; b[12] = (byte) value.length;
        System.arraycopy(value, 0, b, 13, value.length); checksum(b); return b;
    }
    public static void main(String[] args) {
        final int[] count = {0}; final long[] timestamp = {0};
        HscanFrameDecoder decoder = new HscanFrameDecoder(new HscanFrameDecoder.Sink() {
            public void record(int function, byte[] data, long at) {
                count[0]++; timestamp[0] = at;
            }
        });
        // i30 PD slot 0x08 (EMS11) as captured in-car: rpm bytes 2-3 little-endian.
        byte[] good = frame(0x08, new byte[] {5, 11, (byte) 0xca, 9, 11, 10, 0, 0x7f});
        for (int chunk : new int[] {1, 7, 263, 264}) {
            decoder.reset(); int before = count[0];
            for (int i = 0; i < good.length; i += chunk)
                decoder.accept(good, i, Math.min(chunk, good.length - i), 1000);
            check(count[0] == before + 1, "fragment size " + chunk);
        }
        int before = count[0];
        byte[] bad = good.clone(); bad[30] ^= 1;
        decoder.accept(bad, 0, 264, 1);
        check(count[0] == before, "bad checksum rejected");
        bad = good.clone(); bad[9] = 2; bad[21] = 0x19; bad[22] = 9; checksum(bad);
        decoder.accept(bad, 0, 264, 1);
        check(count[0] == before, "malformed second item rejects entire batch");
        bad = good.clone(); bad[200] = 1; checksum(bad);
        decoder.accept(bad, 0, 264, 1);
        check(count[0] == before, "nonzero padding rejected");
        bad = good.clone(); bad[9] = 85; checksum(bad);
        decoder.accept(bad, 0, 264, 1);
        check(count[0] == before, "oversized count rejected");
        bad = good.clone(); bad[8] = (byte) 200; checksum(bad);
        decoder.accept(bad, 0, 264, 1);
        check(count[0] == before, "wrong payload type rejected");
        decoder.accept(new byte[] {1, 2, (byte) 255, 11}, 0, 4, 1);
        decoder.accept(good, 0, 100, 1);
        check(count[0] == before, "partial frame withheld");
        decoder.accept(good, 100, 164, 123);
        check(count[0] == ++before && timestamp[0] == 123, "resync and completion timestamp");
        decoder.accept(good, 0, 100, 1); decoder.reset();
        decoder.accept(good, 100, 164, 1);
        check(count[0] == before, "reset cannot join old fragments");
        // the HSCAN log line: each way of having no values reads differently, and the counts are the decoder's own
        HscanFrameDecoder k = new HscanFrameDecoder(new HscanFrameDecoder.Sink() { public void record(int f, byte[] d, long at) { } });
        check(k.link(false, "Connection refused", 0, 0, true, "s").equals("HSCAN pd_kr: not connected, Connection refused, 0 reads 0 B, blocks 0 bad 0 dropped 0, values 0, s"), k.link(false, "Connection refused", 0, 0, true, "s"));
        check(k.link(true, "connected", 0, 0, true, "s").startsWith("HSCAN pd_kr: nothing came, connected,"), "nothing sent");
        k.accept(good, 0, 12, 1); check(k.link(true, "connected", 1, 12, true, "s").contains(": came, no whole block,"), "short messages only");
        k.reset(); bad = good.clone(); bad[200] = 1; checksum(bad); k.accept(bad, 0, 264, 1); check(k.link(true, "connected", 1, 264, true, "s").contains(": blocks, all dropped,") && k.dropped == 1, "dropped for its shape");
        k.accept(frame(0x30, new byte[8]), 0, 264, 1); check(k.link(true, "connected", 2, 528, true, "s").contains(": blocks, no slot of the table,") && k.blocks == 2, "another car's table");
        k.accept(good, 0, 264, 1); check(k.link(true, "connected", 3, 792, false, "s").contains(": values, not let in,") && k.link(true, "connected", 3, 792, true, "s").contains(": values, connected, 3 reads 792 B, blocks 3 bad 0 dropped 1, values 1, s"), "ignition off, then values");
        bad = good.clone(); bad[30] ^= 1; k.accept(bad, 0, 264, 1); check(k.badSums == 1 && k.records == 1, "bad checksum counted");
        decoder.accept(good, 0, 264, 2);
        check(count[0] == ++before, "fresh frame after reset");
        decoder.accept(frame(0x68, new byte[8]), 0, 264, 2);
        decoder.accept(frame(0x07, new byte[8]), 0, 264, 2); // JSN BAT11 slot: not a PD slot
        decoder.accept(frame(0x08, new byte[5]), 0, 264, 2);
        check(count[0] == before, "unknown function, JSN-only function and wrong known size ignored");
        for (int function : new int[] {0x01, 0x02, 0x04, 0x09, 0x0a, 0x0c, 0x0e, 0x10, 0x12, 0x13, 0x14, 0x17, 0x19, 0x1b, 0x1c, 0x1d, 0x1f, 0x21}) {
            byte[] value = frame(function, new byte[function == 0x02 || function == 0x1c ? 4 : function == 0x19 ? 5 : function == 0x12 ? 7 : function == 0x21 ? 6 : 8]);
            decoder.accept(value, 0, 264, 2);
            check(count[0] == ++before, "allowlisted function " + function);
        }
        // another car's slots (CarModel.slot): the JS's EMS20 comes at 0x22 and is handed on as the PD's 0x21; its CLU15 at 0x21 is dropped
        final int[] got = {-1};
        HscanFrameDecoder car = new HscanFrameDecoder(new HscanFrameDecoder.Sink() { public void record(int function, byte[] data, long at) { got[0] = function; } });
        int[][] want = {{0x22, 6, -1, 0x21}, {0x21, 6, 0x21, -1}, {0x21, 8, -1, -1}, {0x08, 8, 0x08, 0x08}, {0x20, 6, 0x20, 0x20}, {0x1f, 8, 0x1f, 0x1f}};   // slot, bytes, the PD, the JS
        for (int[] w : want) for (int js = 0; js < 2; js++) {
            com.veloster.vehicle.CarModel.use(js == 1 ? "js_kr" : "pd_kr"); got[0] = -1; car.accept(frame(w[0], new byte[w[1]]), 0, 264, 1);
            check(got[0] == w[2 + js], (js == 1 ? "JS" : "PD") + " slot " + w[0] + " of " + w[1] + " bytes -> " + got[0]);
        }
        // the LF facelift: ESP12 7 bytes and EMS20 3 bytes, handed on at the PD's lengths; its 2 byte TPMS11 too (lamps only)
        int[][] lf = {{0x11, 7, 0x13, 8}, {0x21, 3, 0x21, 6}, {0x21, 2, -1, 0}, {0x1e, 8, 0x0e, 8}, {0x26, 8, -1, 0}};   // slot, bytes, the PD's slot, its bytes
        final int[] size = {0};
        HscanFrameDecoder lfd = new HscanFrameDecoder(new HscanFrameDecoder.Sink() { public void record(int function, byte[] data, long at) { got[0] = function; size[0] = data.length; } });
        // the Grandeur IG: the gateway's messages under numbers of their own, which no other car's frame reaches
        int[][] igs = {{0x02, 8, 0x100, 8}, {0x03, 6, 0x101, 6}, {0x06, 6, 0x102, 6}, {0x03, 4, -1, 0}, {0x0b, 8, 0x08, 8}, {0x15, 8, 0x13, 8}, {0x21, 6, 0x21, 6}, {0x01, 6, -1, 0}, {0x20, 6, -1, 0}, {0x25, 8, -1, 0}};
        com.veloster.vehicle.CarModel.use("ig_kr");
        for (int[] w : igs) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1); check(got[0] == w[2] && size[0] == w[3], "IG slot " + w[0] + " of " + w[1] + " bytes -> " + got[0] + " of " + size[0]); }
        for (String p : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr"}) { com.veloster.vehicle.CarModel.use(p);
            for (int f = 0; f < 256; f++) for (int n : new int[] {6, 8}) { got[0] = -1; lfd.accept(frame(f, new byte[n]), 0, 264, 1); check(got[0] < 0x100, p + ": no IG message from slot " + f); } }
        com.veloster.vehicle.CarModel.use("lffl_kr");
        for (int[] w : lf) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1);
            check(got[0] == w[2] && size[0] == w[3], "LF slot " + w[0] + " of " + w[1] + " bytes -> " + got[0] + " of " + size[0]); }
        // the AD facelift: the Veloster N's numbers at the PD's lengths; the PD's own numbers are other messages there
        int[][] pe = {{0x20, 8, 0x08, 8}, {0x73, 8, 0x09, 8}, {0x10, 4, 0x02, 4}, {0x53, 5, 0x19, 5}, {0x5e, 8, 0x1d, 8}, {0x60, 8, 0x1f, 8}, {0x76, 6, 0x21, 6}, {0x66, 6, 0x20, 6}, {0x28, 8, 0x0e, 8}, {0x53, 6, -1, 0}, {0x08, 8, -1, 0}, {0x02, 4, -1, 0}, {0x5a, 4, -1, 0}, {0x00, 8, -1, 0}};
        com.veloster.vehicle.CarModel.use("adpe_kr");
        for (int[] w : pe) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1);
            check(got[0] == w[2] && size[0] == w[3], "AD PE slot " + w[0] + " of " + w[1] + " bytes -> " + got[0] + " of " + size[0]); }
        // the Kona on the IG's table; the Santa Fe's SAS11 of 6 bytes, handed on as the PD's 5
        com.veloster.vehicle.CarModel.use("os_kr");
        for (int[] w : igs) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1); check(got[0] == w[2] && size[0] == w[3], "Kona slot " + w[0]); }
        com.veloster.vehicle.CarModel.use("tm_kr"); got[0] = -1; lfd.accept(frame(0x53, new byte[6]), 0, 264, 1); check(got[0] == 0x19 && size[0] == 5, "Santa Fe SAS11: " + got[0] + " of " + size[0]);
        com.veloster.vehicle.CarModel.use("tlfl_kr"); got[0] = -1; lfd.accept(frame(0x53, new byte[6]), 0, 264, 1); check(got[0] == -1, "the Tucson's has 5");
        // the Grandeur IG facelift: the AD facelift's slots, the gateway's speed / odometer / range, ACU13 at 0x7f; the cluster's messages dropped as the stock parser does
        int[][] ig19 = {{0x20, 8, 0x08, 8}, {0x73, 8, 0x09, 8}, {0x5e, 8, 0x1d, 8}, {0x60, 8, 0x1f, 8}, {0x66, 6, 0x20, 6}, {0x66, 2, -1, 0}, {0x53, 5, 0x19, 5}, {0x53, 6, -1, 0}, {0x78, 8, 0x100, 8}, {0x79, 6, 0x101, 6}, {0x79, 8, -1, 0}, {0x7b, 6, 0x102, 6}, {0x7a, 2, -1, 0}, {0x10, 4, -1, 0}, {0x11, 4, -1, 0}, {0x12, 8, -1, 0}, {0x08, 8, -1, 0}};
        Object[][] own = {{"vf_kr", new int[][] {{0x02, 8, 0x103, 8}, {0x13, 6, 0x14, 8}, {0x14, 4, 0x108, 4}, {0x19, 5, 0x19, 5}, {0x1b, 8, 0x109, 8}, {0x1f, 8, -1, 0}, {0x00, 8, -1, 0}}},
            {"nc18_kr", new int[][] {{0x12, 4, 0x108, 4}, {0x17, 5, 0x19, 5}, {0x1d, 2, -1, 0}, {0x1f, 8, 0x0a, 8}}},
            {"lfflhev_kr", new int[][] {{0x04, 8, 0x01, 8}, {0x15, 8, 0x100, 8}, {0x16, 3, 0x101, 6}, {0x17, 6, 0x10e, 6}, {0x23, 4, 0x1c, 4}, {0x26, 2, -1, 0}, {0x02, 8, -1, 0}}},
            {"aehev_kr", new int[][] {{0x16, 3, 0x101, 6}, {0x1f, 4, 0x109, 8}, {0x20, 8, 0x111, 8}, {0x05, 8, -1, 0}}}, {"aephev_kr", new int[][] {{0x20, 4, 0x109, 8}, {0x21, 8, 0x111, 8}, {0x1f, 8, -1, 0}}},
            {"ighev_kr", new int[][] {{0x01, 8, 0x00, 8}, {0x09, 8, 0x10b, 8}, {0x16, 3, 0x101, 6}, {0x1f, 4, 0x109, 8}, {0x20, 8, 0x110, 8}, {0x05, 8, -1, 0}, {0x23, 8, -1, 0}}}, {"ighev19_kr", new int[][] {{0x15, 8, 0x100, 8}, {0x20, 8, 0x110, 8}, {0x06, 8, -1, 0}}}};
        for (Object[] o : own) { com.veloster.vehicle.CarModel.use((String) o[0]);
            for (int[] w : (int[][]) o[1]) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1); check(got[0] == w[2] && size[0] == w[3], o[0] + " slot " + Integer.toHexString(w[0]) + " of " + w[1] + " bytes -> " + got[0] + " of " + size[0]); } }
        com.veloster.vehicle.CarModel.use("ig19_kr");
        for (int[] w : ig19) { got[0] = -1; size[0] = 0; lfd.accept(frame(w[0], new byte[w[1]]), 0, 264, 1); check(got[0] == w[2] && size[0] == w[3], "IG facelift slot " + Integer.toHexString(w[0]) + " of " + w[1] + " bytes -> " + got[0] + " of " + size[0]); }
        // SCC12 and LKAS11: the PD's only, whatever slot another car has them at
        for (String p : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
            com.veloster.vehicle.CarModel.use(p); int n = 0;
            for (int f = 0; f < 256; f++) for (int bytes = 7; bytes < 9; bytes++) { got[0] = -1; lfd.accept(frame(f, new byte[bytes]), 0, 264, 1); if (got[0] == 0x15 || got[0] == 0x1a) n++; }
            check(n == (p.equals("pd_kr") ? 2 : 0), p + " hands on " + n + " cruise and lane slots");
        }
        // the table check, for the log: slots and lengths only
        HscanFrameDecoder.Sink off = new HscanFrameDecoder.Sink() { public void record(int function, byte[] data, long at) { } };
        for (String p : new String[] {"pd_kr", "ad_kr", "js_kr", "lffl_kr", "adpe_kr", "ig_kr", "os_kr", "os19_kr", "tlfl_kr", "qx_kr", "tm_kr", "ig19_kr", "vf_kr", "vfsd_kr", "nc18_kr", "lfflhev_kr", "lfflphev_kr", "aehev_kr", "aephev_kr", "ighev_kr", "ighev19_kr"}) {
            com.veloster.vehicle.CarModel car1 = com.veloster.vehicle.CarModel.of(p); com.veloster.vehicle.CarModel.use(p); HscanFrameDecoder t = new HscanFrameDecoder(off);
            check(t.table().startsWith("TABLE " + p + ": unknown, 0 of "), t.table()); int n = 0;
            for (int f = 0; f < 256; f++) { int full = HscanFrameDecoder.read(car1, car1.slot(f)); if (full < 0) continue; n++; t.accept(frame(f, new byte[car1.sent(car1.slot(f), full)]), 0, 264, 1); }
            check(t.table().equals("TABLE " + p + ": match, " + n + " of " + n + " as expected, differs -, silent -, unread -"), t.table());
            t.accept(frame(0xfe, new byte[] {1, 2, 3}), 0, 264, 1); check(t.table().endsWith("unread fe:3") && t.table().contains(": match,"), "a slot the table does not read: " + t.table());
        }
        com.veloster.vehicle.CarModel.use("ig_kr"); HscanFrameDecoder t = new HscanFrameDecoder(off);   // the PD's stream on the IG's table
        t.accept(frame(0x02, new byte[4]), 0, 264, 1); t.accept(frame(0x03, new byte[4]), 0, 264, 1); t.accept(frame(0x0b, new byte[8]), 0, 264, 1); t.accept(frame(0x04, new byte[8]), 0, 264, 1);
        check(t.table().startsWith("TABLE ig_kr: differs, 1 of ") && t.table().contains(", differs 02:4/8 03:4/6, silent 00 06 07 ") && t.table().endsWith(", unread 04:8"), "the wrong table: " + t.table());
        byte[] broken = frame(0x06, new byte[4]); broken[30] ^= 1; t.accept(broken, 0, 264, 1); check(!t.table().contains("06:4"), "a frame with a bad checksum is not counted");
        com.veloster.vehicle.CarModel.use("pd_kr");
        System.out.println("PASS " + checks + " synthetic HSCAN decoder checks");
    }
}
