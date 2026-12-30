package studio.booger.util.render.sky;

public final class SkyAnimationClock {
    private long lastNanos;
    private double seconds;
    private boolean started;

    public double advance(long nowNanos, double speed) {
        if (started) {
            double delta = Math.clamp((nowNanos - lastNanos) / 1_000_000_000.0, 0.0, 0.1);
            if (Double.isFinite(speed)) seconds += delta * Math.clamp(speed, 0.0, 5.0);
        }
        lastNanos = nowNanos;
        started = true;
        return seconds;
    }

    public void reset() {
        lastNanos = 0;
        seconds = 0.0;
        started = false;
    }
}
