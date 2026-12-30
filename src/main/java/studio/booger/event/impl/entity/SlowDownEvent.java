package studio.booger.event.impl.entity;

import studio.booger.event.Event;

public class SlowDownEvent extends Event {
    private float factor;

    public SlowDownEvent(float factor) {
        this.factor = factor;
    }

    public float getFactor() {
        return factor;
    }

    public void setFactor(float factor) {
        this.factor = factor;
    }
}
