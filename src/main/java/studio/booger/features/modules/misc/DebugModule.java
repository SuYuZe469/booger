package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.debug.PacketDebugLog;
import studio.booger.util.debug.PacketDescriber;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.concurrent.*;

public class DebugModule extends Module {

    public enum Page {
        GENERAL,
        SERVER,
        CLIENT
    }

    public enum PacketMode {
        NONE,
        CANCEL,
        DELAY
    }

    public final Setting<Page> page = mode("Page", Page.SERVER);

    public final Setting<Boolean> chat = bool("Chat", true);
    public final Setting<Boolean> file = bool("FileLog", false);
    public final Setting<Boolean> ignoreKeepAlive = bool("IgnoreKeepAlive", true);

    public final Setting<Boolean> enableAllServer = bool("EnableAllServer", false);
    public final Setting<Boolean> enableAllClient = bool("EnableAllClient", false);

    private static class PacketControl {
        final Setting<Boolean> enabled;
        final Setting<PacketMode> mode;
        final Setting<Integer> delayTime;

        PacketControl(Setting<Boolean> enabled, Setting<PacketMode> mode, Setting<Integer> delayTime) {
            this.enabled = enabled;
            this.mode = mode;
            this.delayTime = delayTime;
        }
    }

    private final Map<PacketType<?>, PacketControl> serverControls = new LinkedHashMap<>();
    private final Map<PacketType<?>, PacketControl> clientControls = new LinkedHashMap<>();

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "PacketDebug-Scheduler");
        t.setDaemon(true);
        return t;
    });

    private final Set<Packet<?>> bypassedSendPackets = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private final PacketDebugLog logger = new PacketDebugLog("debug");

    public DebugModule() {
        super("Debug", "Exhaustive packet inspector with cancel & delay control.", Category.MISC);

        chat.setVisibility(v -> page.getValue() == Page.GENERAL);
        file.setVisibility(v -> page.getValue() == Page.GENERAL);
        ignoreKeepAlive.setVisibility(v -> page.getValue() == Page.GENERAL);

        enableAllServer.setVisibility(v -> page.getValue() == Page.SERVER || page.getValue() == Page.GENERAL);
        enableAllClient.setVisibility(v -> page.getValue() == Page.CLIENT || page.getValue() == Page.GENERAL);

        registerAndDumpAllPackets();
    }

    private void registerAndDumpAllPackets() {
        Field[] fields = GamePacketTypes.class.getDeclaredFields();

        List<String> serverDumpList = new ArrayList<>();
        List<String> clientDumpList = new ArrayList<>();

        for (Field field : fields) {
            try {
                field.setAccessible(true);
                Object val = field.get(null);

                if (!(val instanceof PacketType<?> packetType)) {
                    continue;
                }

                PacketFlow flow = packetType.flow();

                String settingName = packetType.id().getPath();

                if (flow == PacketFlow.CLIENTBOUND) {

                    Setting<Boolean> s = bool(settingName, false);
                    s.setVisibility(v -> page.getValue() == Page.SERVER);

                    Setting<PacketMode> m = mode(settingName + "_Mode", PacketMode.NONE);
                    m.setParent(s);
                    m.setVisibility(v -> page.getValue() == Page.SERVER && s.getValue() && s.isExpanded());

                    Setting<Integer> d = num(settingName + "_Delay", 100, 10, 5000, 10);
                    d.setParent(s);
                    d.setVisibility(v -> page.getValue() == Page.SERVER && s.getValue() && s.isExpanded() && m.getValue() == PacketMode.DELAY);

                    serverControls.put(packetType, new PacketControl(s, m, d));
                    serverDumpList.add(String.format(Locale.ROOT, "[ServerPacket] %-35s -> ID: %s", settingName, packetType.id()));

                } else if (flow == PacketFlow.SERVERBOUND) {

                    Setting<Boolean> s = bool(settingName, false);
                    s.setVisibility(v -> page.getValue() == Page.CLIENT);

                    Setting<PacketMode> m = mode(settingName + "_Mode", PacketMode.NONE);
                    m.setParent(s);
                    m.setVisibility(v -> page.getValue() == Page.CLIENT && s.getValue() && s.isExpanded());

                    Setting<Integer> d = num(settingName + "_Delay", 100, 10, 5000, 10);
                    d.setParent(s);
                    d.setVisibility(v -> page.getValue() == Page.CLIENT && s.getValue() && s.isExpanded() && m.getValue() == PacketMode.DELAY);

                    clientControls.put(packetType, new PacketControl(s, m, d));
                    clientDumpList.add(String.format(Locale.ROOT, "[ClientPacket] %-35s -> ID: %s", settingName, packetType.id()));
                }
            } catch (Throwable ignored) {
            }
        }

        Collections.sort(serverDumpList);
        Collections.sort(clientDumpList);
        dumpRegistryToFile(serverDumpList, clientDumpList);

        System.out.println("[DebugModule] Successfully loaded " + serverControls.size() + " Server packets and " + clientControls.size() + " Client packets.");
    }

    private void dumpRegistryToFile(List<String> serverList, List<String> clientList) {
        try {
            Path directory = FabricLoader.getInstance().getGameDir().resolve("booger").resolve("packetlog");
            Files.createDirectories(directory);
            Path dumpFile = directory.resolve("all_packets_registry.log");

            try (BufferedWriter writer = Files.newBufferedWriter(dumpFile, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

                writer.write("================================================================================");
                writer.newLine();
                writer.write("          Minecraft 1.21.11 官方网络数据包完整注册表 (共 " + (serverList.size() + clientList.size()) + " 个)");
                writer.newLine();
                writer.write("================================================================================");
                writer.newLine();
                writer.newLine();

                writer.write("------------------ 【CLIENT 客户端上传包 (共 " + clientList.size() + " 个)】 ------------------");
                writer.newLine();
                for (String line : clientList) {
                    writer.write(line);
                    writer.newLine();
                }
                writer.newLine();

                writer.write("------------------ 【SERVER 服务端下发包 (共 " + serverList.size() + " 个)】 ------------------");
                writer.newLine();
                for (String line : serverList) {
                    writer.write(line);
                    writer.newLine();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onEnable() {
        bypassedSendPackets.clear();
        logger.open(chat.getValue(), file.getValue());
    }

    @Override
    public void onDisable() {
        bypassedSendPackets.clear();
        logger.close();
    }

    @SuppressWarnings("unchecked")
    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (!isEnabled()) return;
        Packet<?> packet = event.getPacket();

        if (ignoreKeepAlive.getValue() && (packet instanceof ClientboundKeepAlivePacket || packet instanceof ClientboundPingPacket)) {
            return;
        }

        PacketControl control = serverControls.get(packet.type());
        boolean isExplicitlyEnabled = control != null && control.enabled.getValue();

        if (enableAllServer.getValue() || isExplicitlyEnabled) {
            String tag = "RECV";
            if (isExplicitlyEnabled && control.mode.getValue() != PacketMode.NONE) {
                tag = (control.mode.getValue() == PacketMode.CANCEL) ? "DROP" : "HOLD";
            }
            logger.line(tag, describePacket(packet));
        }

        if (isExplicitlyEnabled && control.mode.getValue() != PacketMode.NONE) {
            if (control.mode.getValue() == PacketMode.CANCEL) {
                event.cancel();
            } else if (control.mode.getValue() == PacketMode.DELAY) {
                event.cancel();
                int delayMs = control.delayTime.getValue();
                scheduler.schedule(() -> {
                    Minecraft.getInstance().execute(() -> {
                        if (mc.getConnection() != null) {
                            try {
                                ((Packet<ClientGamePacketListener>) packet).handle(mc.getConnection());
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }, delayMs, TimeUnit.MILLISECONDS);
            }
        }
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (!isEnabled()) return;
        Packet<?> packet = event.getPacket();

        if (bypassedSendPackets.remove(packet)) {
            return;
        }

        if (ignoreKeepAlive.getValue() && (packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundPongPacket)) {
            return;
        }

        PacketControl control = clientControls.get(packet.type());
        boolean isExplicitlyEnabled = control != null && control.enabled.getValue();

        if (enableAllClient.getValue() || isExplicitlyEnabled) {
            String tag = "SEND";
            if (isExplicitlyEnabled && control.mode.getValue() != PacketMode.NONE) {
                tag = (control.mode.getValue() == PacketMode.CANCEL) ? "DROP" : "HOLD";
            }
            logger.line(tag, describePacket(packet));
        }

        if (isExplicitlyEnabled && control.mode.getValue() != PacketMode.NONE) {
            if (control.mode.getValue() == PacketMode.CANCEL) {
                event.cancel();
            } else if (control.mode.getValue() == PacketMode.DELAY) {
                event.cancel();
                int delayMs = control.delayTime.getValue();
                scheduler.schedule(() -> {
                    if (mc.getConnection() != null) {
                        bypassedSendPackets.add(packet);
                        mc.getConnection().send(packet);
                    }
                }, delayMs, TimeUnit.MILLISECONDS);
            }
        }
    }

    private String describePacket(Packet<?> packet) {
        String baseDesc = PacketDescriber.describe(packet);
        if (!baseDesc.startsWith(packet.getClass().getSimpleName())) {
            return baseDesc;
        }

        if (packet instanceof ClientboundExplodePacket explode) {
            Vec3 center = explode.center();
            String kbStr = explode.playerKnockback()
                    .map(v -> String.format(Locale.ROOT, " kb=(%.2f, %.2f, %.2f)", v.x, v.y, v.z))
                    .orElse("");
            return String.format(Locale.ROOT, "%-22s pos=(%.2f, %.2f, %.2f) radius=%.2f blocks=%d%s",
                    "Explode", center.x, center.y, center.z, explode.radius(), explode.blockCount(), kbStr);
        }

        if (packet instanceof ClientboundSetEntityMotionPacket motion) {
            Vec3 vec = motion.getMovement();
            return String.format(Locale.ROOT, "%-22s entity=%d motion=(%.3f, %.3f, %.3f)",
                    "EntityMotion", motion.getId(), vec.x, vec.y, vec.z);
        }

        if (packet instanceof ServerboundUseItemPacket useItem) {
            return String.format(Locale.ROOT, "%-22s hand=%s seq=%d rot=(%.1f, %.1f)",
                    "UseItem", useItem.getHand(), useItem.getSequence(), useItem.getYRot(), useItem.getXRot());
        }

        if (packet instanceof ServerboundUseItemOnPacket useOn) {
            return String.format(Locale.ROOT, "%-22s hand=%s pos=%s side=%s seq=%d",
                    "UseItemOn", useOn.getHand(), useOn.getHitResult().getBlockPos().toShortString(),
                    useOn.getHitResult().getDirection(), useOn.getSequence());
        }

        if (packet instanceof ServerboundPlayerActionPacket action) {
            return String.format(Locale.ROOT, "%-22s action=%s pos=%s dir=%s seq=%d",
                    "PlayerAction", action.getAction(), action.getPos().toShortString(),
                    action.getDirection(), action.getSequence());
        }

        if (packet instanceof ServerboundSetCarriedItemPacket slot) {
            return String.format(Locale.ROOT, "%-22s slot=%d", "SetCarriedItem", slot.getSlot());
        }

        if (packet instanceof ServerboundSwingPacket swing) {
            return String.format(Locale.ROOT, "%-22s hand=%s", "Swing", swing.getHand());
        }

        if (packet instanceof ClientboundBlockUpdatePacket blockUpdate) {
            return String.format(Locale.ROOT, "%-22s pos=%s block=%s",
                    "BlockUpdate", blockUpdate.getPos().toShortString(), blockUpdate.getBlockState().getBlock().getName().getString());
        }

        if (packet instanceof ClientboundDamageEventPacket damage) {
            return String.format(Locale.ROOT, "%-22s entity=%d", "DamageEvent", damage.entityId());
        }

        return String.format(Locale.ROOT, "%-22s", packet.type().id().getPath());
    }
}
