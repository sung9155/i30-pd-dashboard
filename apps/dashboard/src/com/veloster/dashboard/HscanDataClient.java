package com.veloster.dashboard;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;
import com.veloster.vehicle.VehicleDash;
import java.io.InputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;

/** Additional read-only subscriber to captured hscand fanout; no OEM startup or handshake. */
final class HscanDataClient {
    interface Gate { boolean accepts(); /** For the log: ignition and stock speed. */ String state(); }
    private final Gate gate;
    private Session session;
    /** The boot rush (VehicleDataClient.early): the decoding runs at background priority until it is over. The reading does not:
     *  hscand writes to every subscriber in turn, the stock ones too. Set by the decoder itself, on its next block: API17's
     *  Thread.setPriority moves the caller, not the thread it is called on, into the background group. */
    static volatile boolean yields;
    private static final long LINK_MS = 20000;   // a 진단 기록 can hold less than a minute of log
    private static com.veloster.vehicle.CarModel carLogged;
    HscanDataClient(Gate gate) { this.gate = gate; }

    synchronized void start() {
        // i30 PD (D-Audio Plus KR). Slots verified on build eng.vmadmin.20260114.084130 (adb getprop, 2026-10-29); values also
        // checked on the Blue Link-less LOW build 20260114.084725 (2026-10-31) and the 2024-02 build 20240205.105401 (2026-11-03);
        // other pd_kr builds are read too (read-only, nothing is sent) and flagged so mismatched slots get reported.
        if (session != null) return;
        // Other cars (owner 12-22): the car table says whether to read at all; RECORD (any other product) reads nothing.
        com.veloster.vehicle.CarModel.use(android.os.Build.PRODUCT);
        com.veloster.vehicle.CarModel car = com.veloster.vehicle.CarModel.current();
        if (car.mode != com.veloster.vehicle.CarModel.FULL && carLogged != car) {   // once per process: start() is retried
            carLogged = car;
            android.util.Log.i("VehicleDash", "CAR " + car.tag() + (car.decodes() ? ": hscan table from the firmware, no capture yet" : ": no hscan"));
        }
        if (!car.decodes()) return;
        String build = android.os.Build.VERSION.INCREMENTAL;
        if (!"eng.vmadmin.20260114.084130".equals(build) && !"eng.vmadmin.20260114.084725".equals(build) && !"eng.vmadmin.20240205.105401".equals(build))
            android.util.Log.w("VehicleDash", "Unverified pd_kr build " + build + ": hscan slots may differ");
        session = new Session();
        session.decoder.start();
        session.reader.start();
    }

    synchronized void stop() {
        if (session == null) return;
        Session old = session; session = null;
        old.close();
    }

    private static final class Chunk {
        final byte[] bytes;
        final long time, sequence;
        Chunk(byte[] source, int count, long time, long sequence) {
            bytes = new byte[count]; System.arraycopy(source, 0, bytes, 0, count);
            this.time = time; this.sequence = sequence;
        }
    }

    private final class Session {
        private final Object delivery = new Object(), socketLock = new Object();
        private final ArrayDeque<Chunk> queue = new ArrayDeque<Chunk>();
        private volatile boolean active = true;
        private LocalSocket socket;
        private long sequence;
        private final HscanFrameDecoder parser;
        final Thread reader, decoder;

        Session() {
            parser = new HscanFrameDecoder(new HscanFrameDecoder.Sink() {
                public void record(int function, byte[] data, long receivedAt) {
                    synchronized (delivery) {
                        if (active && gate.accepts()) { VehicleDash.hscanPd(0xc7, function, data, receivedAt); delivered = true; }
                    }
                }
            });
            reader = new Thread(new Runnable() { public void run() { receive(); } }, "n-hscan-read");
            decoder = new Thread(new Runnable() { public void run() { decode(); } }, "n-hscan-decode");
            reader.setDaemon(true); decoder.setDaemon(true);
        }

        void close() {
            // Serialize with delivery, never with a native read or queue consumer.
            synchronized (delivery) { active = false; }
            synchronized (queue) { queue.clear(); queue.notifyAll(); }
            synchronized (socketLock) { closeSocket(socket); socket = null; }
            reader.interrupt(); decoder.interrupt();
        }

        // reader thread, for the diagnostic log (link)
        private int reads, logged; private long bytes, linkAt = SystemClock.elapsedRealtime() + LINK_MS; private String failure = ""; private boolean flowing;
        /** One line when the values start, then one every LINK_MS for as long as none come: no timer, a quiet link wakes the reader twice a second. */
        private void link(boolean up) {
            int n = parser.records; boolean open = gate.accepts(), now = n != logged && open;
            if (now && !flowing) linkAt = 0;
            long at = SystemClock.elapsedRealtime(); if (at < linkAt) return;
            linkAt = at + LINK_MS; logged = n; if (now && flowing) return;
            flowing = now;
            android.util.Log.i("VehicleDash", parser.link(up, up ? "connected" : failure, reads, bytes, open, gate.state()));
        }

        private void receive() {
            byte[] buffer = new byte[4096];
            try {
                while (active) {
                    LocalSocket current = new LocalSocket();
                    synchronized (socketLock) {
                        if (!active) { closeSocket(current); break; }
                        socket = current;
                    }
                    sequence++; // A gap invalidates partial packets across reconnections.
                    synchronized (queue) { queue.clear(); }
                    try {
                        current.connect(new LocalSocketAddress("hscan_mux", LocalSocketAddress.Namespace.ABSTRACT));
                        current.setSoTimeout(500); // API17 needs connect before setting options.
                        InputStream input = current.getInputStream();
                        while (active) {
                            int n;
                            try { n = input.read(buffer); }
                            catch (IOException failure) { if (idle(failure)) { link(true); continue; } throw failure; }
                            if (n < 0) { failure = "closed"; break; }
                            if (n == 0) continue;
                            reads++; bytes += n; link(true);
                            Chunk chunk = new Chunk(buffer, n, SystemClock.elapsedRealtime(), ++sequence);
                            synchronized (queue) {
                                if (!active) break;
                                // Never wait for model/rendering work. Sequence gaps reset partial frames.
                                if (queue.size() == 32) queue.removeFirst();
                                queue.addLast(chunk); queue.notifyAll();
                            }
                        }
                    } catch (IOException unavailable) {
                        failure = String.valueOf(unavailable.getMessage());   // no diagnostic/handshake fallback; readings expire normally
                    } finally {
                        synchronized (socketLock) {
                            closeSocket(current);
                            if (socket == current) socket = null;
                        }
                    }
                    if (active) link(false);
                    if (active) try { Thread.sleep(2000); }
                    catch (InterruptedException stopped) { break; }
                }
            } finally { close(); }
        }

        /** A read that only timed out (SO_RCVTIMEO, 500 ms of a quiet bus). API17 LocalSocket can report it as a plain
         *  IOException (EAGAIN: "Try again") rather than SocketTimeoutException; taken as a lost link it cost a reconnect
         *  and up to 2.5 s without data. Same rule as the Linuchan5468 i30 PD fork (MIT), HscanReadPolicy. */
        private boolean idle(IOException e) {
            if (e instanceof InterruptedIOException) return true;   // SocketTimeoutException is one
            String m = e.getMessage();
            return "Try again".equals(m) || "Resource temporarily unavailable".equals(m);
        }

        private boolean delivered;   // decoder thread: a record of the chunk being parsed reached the model
        private void decode() {
            long previous = -1, tableAt = 0;
            boolean yielding = false;
            try {
                while (active) {
                    if (yielding != yields) { yielding = yields; android.os.Process.setThreadPriority(yielding ? android.os.Process.THREAD_PRIORITY_BACKGROUND : android.os.Process.THREAD_PRIORITY_DEFAULT); }
                    Chunk chunk;
                    synchronized (queue) {
                        while (active && queue.isEmpty()) queue.wait();
                        if (!active) break;
                        chunk = queue.removeFirst();
                    }
                    if (chunk.sequence != previous + 1) parser.reset();
                    previous = chunk.sequence;
                    // One bad frame must not end the process (an uncaught exception in any thread kills the app).
                    try { delivered = false; parser.accept(chunk.bytes, 0, chunk.bytes.length, chunk.time); if (delivered) VehicleDash.hscanArrived(); }   // the engine ticks on the block (CarEngine.Pace)
                    catch (RuntimeException badFrame) { android.util.Log.w("VehicleDash", "hscan frame dropped", badFrame); parser.reset(); }
                    // the diagnostic log's table check: no timer of its own, 10 s after the first block, then once a minute
                    if (tableAt == 0) tableAt = chunk.time + 10000;
                    else if (chunk.time >= tableAt) { tableAt = chunk.time + 60000; android.util.Log.i("VehicleDash", parser.table()); }
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } finally { close(); }
        }
    }

    private static void closeSocket(LocalSocket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
}
