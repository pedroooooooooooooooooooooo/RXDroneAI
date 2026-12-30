package br.jp.rxfpv;

import java.util.Arrays;

/** Passive timing in the phone's monotonic clock, not end-to-end radio/display latency.
 * Only distinct source frames are counted, even when the surface redraws.
 */
final class FrameTiming {
    private final long[] samples = new long[120];
    private int count, next, session, epoch;
    private long index;
    private boolean hasFrame;

    synchronized boolean record(int s, int e, long i, long received, long submitted) {
        if (submitted < received) return false;
        if (hasFrame && s == session && e == epoch && i == index) return false;
        if (!hasFrame || s != session || e != epoch) {
            count = next = 0;
        }
        session = s; epoch = e; index = i; hasFrame = true;
        samples[next] = submitted - received;
        next = (next + 1) % samples.length;
        if (count < samples.length) count++;
        return true;
    }

    synchronized Snapshot snapshot(int s, int e) {
        if (!hasFrame || session != s || epoch != e || count == 0)
            return new Snapshot(0, -1, -1);
        long[] copy = Arrays.copyOf(samples, count);
        Arrays.sort(copy);
        return new Snapshot(count, copy[(count - 1) / 2], copy[(int)Math.ceil(count * .95) - 1]);
    }

    static final class Snapshot {
        final int count;
        final long p50, p95;
        Snapshot(int count, long p50, long p95) {
            this.count = count; this.p50 = p50; this.p95 = p95;
        }
    }
}
