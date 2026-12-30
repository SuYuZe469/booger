package studio.booger.util.render.sky;

final class SkyUpdateSchedule {
    private static final long MIN_INTERVAL = 8_333_333L;
    private double credit;
    private double costMillis = 4.0;
    private double displayMillis = 0.2;
    private long lastUpdate;

    boolean update(long now, double budgetMillis, boolean invalid) {
        double extraCost = Math.max(0.05, costMillis - displayMillis);
        credit = Math.min(extraCost * 2, credit + Math.max(0.01, budgetMillis - displayMillis));
        if (invalid || (now - lastUpdate >= MIN_INTERVAL && credit >= extraCost)) {
            credit = Math.max(-extraCost, credit - extraCost);
            lastUpdate = now;
            return true;
        }
        return false;
    }

    void measured(double millis) {
        if (!Double.isFinite(millis) || millis <= 0) return;
        costMillis = Math.max(0.1, Math.min(100, costMillis * 0.5 + millis * 0.5));
    }

    void reset() {
        credit = 0;
        costMillis = 4.0;
        displayMillis = 0.2;
        lastUpdate = 0;
    }

    void measuredDisplay(double millis) {
        if (!Double.isFinite(millis) || millis <= 0) return;
        displayMillis = Math.max(0.01, Math.min(20.0, displayMillis * 0.8 + millis * 0.2));
    }
}
