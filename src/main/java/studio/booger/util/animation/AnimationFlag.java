package studio.booger.util.animation;

public final class AnimationFlag {
    private Easing easing;
    private final float length;
    private float previous;
    private float current;
    private long time = System.currentTimeMillis();

    public AnimationFlag(Easing easing, float length) {
        this.easing = easing;
        this.length = length;
    }

    public float getAndUpdate(float value) {
        float rendered = get();
        if (!Float.isNaN(value) && current != value) {
            previous = rendered;
            current = value;
            time = System.currentTimeMillis();
        }
        return rendered;
    }

    public float get() {
        return easing.incOrDec(Easing.toDelta(time, length), previous, current);
    }

    public void force(float value) {
        previous = value;
        current = value;
        time = System.currentTimeMillis();
    }

    public void setEasing(Easing easing) {
        this.easing = easing;
    }
}
