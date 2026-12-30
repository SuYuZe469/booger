package studio.booger.event.impl.entity.player;

import studio.booger.event.Event;

public class TickEvent extends Event {
    public static class Post extends TickEvent { }

    public static class Pre extends TickEvent { }
}
