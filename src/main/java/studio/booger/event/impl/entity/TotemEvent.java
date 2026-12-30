package studio.booger.event.impl.entity;

import studio.booger.event.Event;
import net.minecraft.world.entity.player.Player;

public class TotemEvent extends Event {
    private final Player player;

    public TotemEvent(Player player) {
        this.player = player;
    }

    public Player getPlayer() {
        return player;
    }
}
