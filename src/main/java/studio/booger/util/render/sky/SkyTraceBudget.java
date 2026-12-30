package studio.booger.util.render.sky;

final class SkyTraceBudget {
    static final int MIN_STRIDE = 2;
    static final int MAX_STRIDE = 4;
    private int stride = MAX_STRIDE;
    private int phase;
    private int underBudget;

    int stride() {
        return stride;
    }

    void measured(double traceMillis, double totalMillis, double budgetMillis, int measuredStride) {
        if (!Double.isFinite(traceMillis) || !Double.isFinite(totalMillis) || traceMillis <= 0 || measuredStride != stride) return;
        double available = Math.max(0.5, budgetMillis * 4.0 - Math.max(0.0, totalMillis - traceMillis));
        if (traceMillis > available * 1.3 && stride < MAX_STRIDE) {
            stride *= 2;
            phase = underBudget = 0;
        } else if (traceMillis * 4.0 < available * 0.8 && stride > MIN_STRIDE) {
            if (++underBudget >= 8) {
                stride /= 2;
                phase = underBudget = 0;
            }
        } else {
            underBudget = 0;
        }
    }

    int offsetX() {
        return offset(phase, stride, 0);
    }

    int offsetY() {
        return offset(phase, stride, 1);
    }

    void advance() {
        phase = (phase + 1) % (stride * stride);
    }

    static int offset(int phase, int stride, int axis) {
        int value = 0;
        for (int bit = stride >> 1, source = axis; bit > 0; bit >>= 1, source += 2) {
            if ((phase & (1 << source)) != 0) value |= bit;
        }
        return value;
    }

    void reset() {
        stride = MAX_STRIDE;
        phase = underBudget = 0;
    }
}
