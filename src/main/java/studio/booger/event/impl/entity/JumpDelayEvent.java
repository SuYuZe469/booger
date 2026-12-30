package studio.booger.event.impl.entity;

import studio.booger.event.Event;

public class JumpDelayEvent extends Event {
    private int delay;

    public JumpDelayEvent(int delay) {
        this.delay = delay;
    }

    public int getDelay() {
        return delay;
    }

    public void setDelay(int delay) {
        this.delay = delay;
    }
}
