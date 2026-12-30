package studio.booger.manager;

import studio.booger.event.impl.entity.DeathEvent;
import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.util.traits.Util;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PopManager implements Util {
    private final Map<String, Integer> popContainer = new ConcurrentHashMap<>();
    private final Map<String, Long> lastPop = new ConcurrentHashMap<>();
    private final Set<UUID> deadPlayers = ConcurrentHashMap.newKeySet();

    public void init() {
        EVENT_BUS.register(this);
    }

    public int getPop(Player player) {
        return popContainer.getOrDefault(player.getName().getString(), 0);
    }

    public long getLastPopMillis(Player player) {
        return player == null ? 0L : lastPop.getOrDefault(player.getName().getString(), 0L);
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (mc.player == null || mc.level == null
                || !(event.getPacket() instanceof ClientboundEntityEventPacket packet)
                || packet.getEventId() != EntityEvent.PROTECTED_FROM_DEATH) {
            return;
        }

        Entity entity = packet.getEntity(mc.level);
        if (!(entity instanceof Player player)) {
            return;
        }

        popContainer.merge(player.getName().getString(), 1, Integer::sum);
        lastPop.put(player.getName().getString(), System.nanoTime() / 1_000_000L);
        EVENT_BUS.post(new TotemEvent(player));
    }

    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) {
            deadPlayers.clear();
            return;
        }

        Set<UUID> visiblePlayers = new HashSet<>();
        for (Player player : mc.level.players()) {
            UUID uuid = player.getUUID();
            visiblePlayers.add(uuid);
            if (!player.isDeadOrDying()) {
                deadPlayers.remove(uuid);
                continue;
            }

            if (deadPlayers.add(uuid)) {

                EVENT_BUS.post(new DeathEvent(player));
                popContainer.remove(player.getName().getString());
                lastPop.remove(player.getName().getString());
            }
        }

        deadPlayers.retainAll(visiblePlayers);
    }
}
