package com.veloster.dashboard;

/** Exact captured250902 stream framing; never interprets arbitrary bytes as CAN IDs. */
final class HscanFrameDecoder {
    interface Sink { void record(int function, byte[] data, long receivedAt); }
    private static final int[] HEADER = {255, 11, 142, 1, 139, 199, 1, 0};
    private final byte[] frame = new byte[264];
    private final Sink sink;
    private int used;
    /** The last length each of the car's own slots came with, 0 = never (table). */
    private final byte[] seen = new byte[256];
    /** For the diagnostic log's link(), written by the decoder thread alone: whole blocks with a good checksum, those with a bad one, the good
     *  ones dropped whole for their shape (batch), the values handed on. */
    volatile int blocks, badSums, dropped, records;
    HscanFrameDecoder(Sink sink) { this.sink = sink; }
    void reset() { used = 0; }

    void accept(byte[] data, int offset, int length, long receivedAt) {
        if (offset < 0 || length < 0 || offset > data.length - length) throw new IndexOutOfBoundsException();
        for (int i = offset; i < offset + length; i++) {
            frame[used++] = data[i];
            // Past the header the prefix cannot change until bytes are dropped, and that path checks it below (from upstream 760eed8f).
            if (used <= HEADER.length) while (used > 0 && !prefix()) discardFirst();
            if (used != frame.length) continue;
            int checksum = 0;
            for (byte b : frame) checksum ^= b & 255;
            if (checksum == 0) {
                blocks++; if (!batch(receivedAt)) dropped++;
                used = 0;
            } else {
                badSums++; discardFirst();
                while (used > 0 && !prefix()) discardFirst();
            }
        }
    }

    /** i30 PD (pd_kr) hscan_mux slots verified in-car 2026-10-29 (i30pd_port/HSCAN_DECODE.md).
     * Function numbers differ from the JSN stream (0x07/0x23/0x53/0x5a/0x6e); unlisted slots are never published. */
    static int expectedSize(int function) {
        switch (function) {
            case 0x00: return 8; // BAT11: battery charge, current, voltage, temperature (since 2026-12-23)
            case 0x01: return 8; // CGW1: driver door (byte1 bit0), wiper speed (byte3)
            case 0x02: return 4; // CLU11: vehicle speed
            case 0x03: return 4; // CLU12: odometer
            case 0x04: return 8; // CLU13: drive mode, range, average fuel economy
            case 0x08: return 8; // EMS11: engine rpm, torque
            case 0x09: return 8; // EMS12: coolant, accelerator pedal
            case 0x0a: return 8; // battery voltage
            case 0x0b: return 8; // byte2 intake air temperature
            case 0x0c: return 8; // EMS16: spark timing
            case 0x0e: return 8; // EMS19: boost pressure
            case 0x10: return 8; // EMS_H12: manual-gearbox gear sent to the cluster (CF_Ems_DesCurGr)
            case 0x12: return 7; // EPB11: electronic parking brake
            case 0x13: return 8; // ESP12: brake pressure, lateral/longitudinal acceleration
            case 0x14: return 8; // outside air temperature (byte3 x 0.5 - 40), both our cars
            case 0x15: return 8; // LKAS11: lane recognition, steering assist (since 2026-12-29, read(): i30 PD only)
            case 0x17: return 8; // MDPS11: driver steering torque
            case 0x19: return 5; // SAS11: steering angle and speed
            case 0x1a: return 8; // SCC12: smart cruise working (since 2026-12-29, read(): i30 PD only)
            case 0x1b: return 8; // TCS13: driver braking, cruise
            case 0x1c: return 4; // TCS / ESC switched off, ABS lamp (Telemetry decodes since 2026-11-08; until 2026-11-11 this table dropped it)
            case 0x1d: return 8; // LVR12: gear selector P/R/N/D/M
            case 0x1f: return 8; // current gear while driving
            case 0x20: return 6; // TPMS: byte1 valid flag, bytes 2-5 tire pressure psi
            case 0x21: return 6; // EMS20: fuel consumption
            case com.veloster.vehicle.CarModel.GW_ODO: return 8;   // Grandeur IG, early and facelift, and Kona: CGW_CP1, odometer
            case com.veloster.vehicle.CarModel.GW_SPEED: return 6; // CGW_CP2, vehicle speed
            case com.veloster.vehicle.CarModel.GW_RANGE: return 6; // CGW_CP5, range
            case com.veloster.vehicle.CarModel.HEV_RANGE: return 6;
            case com.veloster.vehicle.CarModel.B1_GWAY2: return 4;
            default: return function >= com.veloster.vehicle.CarModel.B1_CLU1 && function <= com.veloster.vehicle.CarModel.HEV_GEAR ? 8 : -1;   // the i40's, the Maxcruz's and the hybrids' own (ABS_LAMP: CarModel.size)
        }
    }

    /** expectedSize for this car: SCC12 and LKAS11 are checked on the i30 PD only, so no other car's are handed on. */
    static int read(com.veloster.vehicle.CarModel car, int function) {
        return (function == 0x15 || function == 0x1a) && !car.cruiseLane() ? -1 : expectedSize(function);
    }

    private boolean prefix() {
        for (int i = 0; i < Math.min(used, HEADER.length); i++)
            if ((frame[i] & 255) != HEADER[i]) return false;
        return true;
    }
    private void discardFirst() { used--; System.arraycopy(frame, 1, frame, 0, used); }

    private boolean batch(long receivedAt) {
        if ((frame[8] & 255) != 0xc7) return false;
        int count = (frame[9] & 255) | ((frame[10] & 255) << 8);
        if (count > 84) return false;
        int offset = 11;
        // Validate the complete batch before publishing any values.
        for (int i = 0; i < count; i++) {
            if (offset + 2 > 263) return false;
            int size = frame[offset + 1] & 255;
            if (size < 1 || size > 8 || offset + 2 + size > 263) return false;
            offset += 2 + size;
        }
        for (int i = offset; i < 263; i++) if (frame[i] != 0) return false;
        offset = 11;
        com.veloster.vehicle.CarModel car = com.veloster.vehicle.CarModel.current();   // another car's slot numbers become the PD's here, once
        for (int i = 0; i < count; i++) {
            int raw = frame[offset++] & 255, function = car.slot(raw), size = frame[offset++] & 255;
            seen[raw] = (byte) size;
            int full = read(car, function);
            if (full > 0 && (size == full || size == car.size(function, full))) {   // another car's frame of another length: the PD's length, the rest 0 or cut
                byte[] value = new byte[full]; System.arraycopy(frame, offset, value, 0, Math.min(size, full));
                sink.record(function, value, receivedAt); records++;
            }
            offset += size;
        }
        return true;
    }

    /** For the diagnostic log only (2026-12-31): how far the car's data gets, so a log of any half minute tells "nothing is sent" from "sent, not
     *  understood" and "sent, not let in". link: how the connection stands; state: the ignition as the app knows it and the stock speed events.
     *  "HSCAN ig_kr: nothing came, connected, 0 reads 0 B, blocks 0 bad 0 dropped 0, values 0, ign unknown, ..." Counts only, no value of the car. */
    String link(boolean up, String link, int reads, long bytes, boolean open, String state) {
        String how = !up ? "not connected" : bytes == 0 ? "nothing came" : blocks == 0 ? "came, no whole block" : records == 0 ? dropped == blocks ? "blocks, all dropped" : "blocks, no slot of the table"
            : !open ? "values, not let in" : "values";
        return "HSCAN " + com.veloster.vehicle.CarModel.current().product + ": " + how + ", " + link + ", " + reads + " reads " + bytes + " B, blocks " + blocks + " bad " + badSums
            + " dropped " + dropped + ", values " + records + ", " + state;
    }

    /** For the diagnostic log only (owner 12-28): the chosen car's table against the slots and lengths that came since the start.
     *  "TABLE ig_kr: match, 20 of 24 as expected, differs -, silent 07 1f, unread 01:6 04:8" (hex slot : bytes, of / the length wanted).
     *  No values. match: every length that came is the table's; it cannot tell two tables with equal lengths apart. Decoder thread. */
    String table() {
        com.veloster.vehicle.CarModel car = com.veloster.vehicle.CarModel.current();
        StringBuilder bad = new StringBuilder(), silent = new StringBuilder(), more = new StringBuilder(); int want = 0, ok = 0;
        for (int raw = 0; raw < 256; raw++) {
            int function = car.slot(raw), full = read(car, function), size = seen[raw]; String slot = " " + (raw < 16 ? "0" : "") + Integer.toHexString(raw);
            if (full < 0) { if (size > 0) more.append(slot).append(':').append(size); continue; }
            want++; int sent = car.sent(function, full);
            if (size == 0) silent.append(slot); else if (size == full || size == sent) ok++; else bad.append(slot).append(':').append(size).append('/').append(sent);
        }
        return "TABLE " + car.product + ": " + (bad.length() > 0 ? "differs" : ok == 0 ? "unknown" : "match") + ", " + ok + " of " + want + " as expected, differs" + none(bad) + ", silent" + none(silent) + ", unread" + none(more);
    }
    private static String none(StringBuilder s) { return s.length() == 0 ? " -" : s.toString(); }
}
