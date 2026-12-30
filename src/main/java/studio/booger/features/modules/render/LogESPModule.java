package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.MessageSignatures;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RenderUtil;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

import java.awt.Color;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LogESPModule extends Module {
    public static LogESPModule INSTANCE;

    public final Setting<Color> box = color("Box", 105, 216, 216, 255);
    public final Setting<Color> fill = color("Fill", 98, 207, 216, 21);
    public final Setting<Color> text = color("Text", 255, 255, 255, 255);
    public final Setting<Boolean> health = bool("Health", true);
    public final Setting<Boolean> totem = bool("Totem", true);
    public final Setting<Boolean> message = bool("Message", true);

    private final Map<UUID, Player> playerCache = new ConcurrentHashMap<>();
    private final Map<UUID, Spot> logoutCache = new ConcurrentHashMap<>();

    public LogESPModule() {
        super("LogESP", "Renders boxes and labels at the positions where players logged out.", Category.RENDER);
        INSTANCE = this;
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        playerCache.clear();
        logoutCache.clear();
    }

    @Oa7hExclude
    @Subscribe
    private void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        playerCache.clear();
        for (Player player : mc.level.players()) {
            if (player != null && player != mc.player) {
                playerCache.put(player.getUUID(), player);
            }
        }
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck()) return;

        if (event.getPacket() instanceof ClientboundPlayerInfoUpdatePacket packet) {
            if (packet.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
                for (ClientboundPlayerInfoUpdatePacket.Entry entry : packet.entries()) {
                    if (entry.gameMode() == GameType.SPECTATOR) continue;
                    Spot spot = logoutCache.remove(entry.profileId());
                    if (spot != null && message.getValue()) {
                        Command.sendMessage("{white}%s {gray}logged back at {white}(%d, %d, %d).",
                                MessageSignatures.GENERAL, spot.name(),
                                Math.round(spot.pos().x), Math.round(spot.pos().y), Math.round(spot.pos().z));
                    }
                }
            }
            return;
        }

        if (event.getPacket() instanceof ClientboundPlayerInfoRemovePacket remove) {
            for (UUID uuid : remove.profileIds()) {
                Player player = playerCache.get(uuid);
                if (player == null || logoutCache.containsKey(uuid)) continue;
                Spot spot = Spot.from(player);
                logoutCache.put(uuid, spot);
                if (message.getValue()) {
                    Command.sendMessage("{white}%s {gray}logged out at {white}(%d, %d, %d).",
                            MessageSignatures.GENERAL, spot.name(),
                            Math.round(spot.pos().x), Math.round(spot.pos().y), Math.round(spot.pos().z));
                }
            }
        }
    }

    @Oa7hExclude
    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;
        for (Spot spot : logoutCache.values()) {
            if (fill.getValue().getAlpha() > 0) {
                RenderUtil.drawBoxFilled(event.getMatrix(), spot.box(), fill.getValue());
            }
            if (box.getValue().getAlpha() > 0) {
                RenderUtil.drawBox(event.getMatrix(), spot.box(), box.getValue(), 1.0f);
            }
            if (text.getValue().getAlpha() > 0) {
                RenderUtil.drawText3D(
                        new Vec3(spot.pos().x, spot.box().maxY + 0.5, spot.pos().z),
                        label(spot), 1.0f, 21.5f, text.getValue().getRGB(), true);
            }
        }
    }

    private String label(Spot spot) {
        String label = spot.name();
        if (health.getValue()) {
            label += " " + Math.round(spot.health() + spot.absorption());
        }
        if (totem.getValue() && spot.pops() > 0) {
            label += " -" + spot.pops();
        }
        return label;
    }

    private record Spot(String name, Vec3 pos, AABB box, float health, float absorption, int pops) {
        private static Spot from(Player player) {
            int pops = Booger.popManager == null ? 0 : Booger.popManager.getPop(player);
            return new Spot(player.getGameProfile().name(), player.position(),
                    player.getBoundingBox(), player.getHealth(), player.getAbsorptionAmount(), pops);
        }
    }
}
