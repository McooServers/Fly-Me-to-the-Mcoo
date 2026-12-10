package dev.flymetothemcoo.core.perf;

import java.util.Arrays;
import java.util.Locale;

/**
 * Deterministic latency sample reducer shared by the pure-core JUnit benchmark and the live
 * dev-hook server benchmark. Input samples are nanoseconds per tick.
 */
public final class LatencyStats {
    private LatencyStats() {
    }

    public record Snapshot(int count, double minMs, double avgMs, double p50Ms,
                           double p95Ms, double p99Ms, double maxMs) {
        public String format(String label) {
            return String.format(Locale.ROOT,
                    "%s n=%d min=%.3f avg=%.3f p50=%.3f p95=%.3f p99=%.3f max=%.3f ms/tick",
                    label, count, minMs, avgMs, p50Ms, p95Ms, p99Ms, maxMs);
        }
    }

    public static Snapshot ofNanos(long[] samples) {
        if (samples == null || samples.length == 0) {
            return new Snapshot(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }
        long[] sorted = Arrays.copyOf(samples, samples.length);
        Arrays.sort(sorted);
        long sum = 0L;
        for (long sample : sorted) {
            sum += sample;
        }
        return new Snapshot(sorted.length,
                sorted[0] / 1_000_000.0,
                sum / (double) sorted.length / 1_000_000.0,
                percentile(sorted, 50.0) / 1_000_000.0,
                percentile(sorted, 95.0) / 1_000_000.0,
                percentile(sorted, 99.0) / 1_000_000.0,
                sorted[sorted.length - 1] / 1_000_000.0);
    }

    private static long percentile(long[] sorted, double percentile) {
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, rank))];
    }
}
