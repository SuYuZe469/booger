package studio.booger.event.impl;

import studio.booger.event.Event;

public class RunGameLoopEvent extends Event {
    public static class Pre extends RunGameLoopEvent {}
    public static class Post extends RunGameLoopEvent {}
}
