package studio.booger.util.debug;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class PacketDescriber {
    private PacketDescriber() {
    }

    public enum Relevance {KEY, MOVE, OTHER}

    public static Relevance relevanceOf(Packet<?> packet) {
        if (packet instanceof ServerboundMovePlayerPacket) return Relevance.MOVE;

        if (packet instanceof ClientboundPlayerCombatKillPacket
                || packet instanceof ClientboundRespawnPacket
                || packet instanceof ClientboundPlayerPositionPacket
                || packet instanceof ClientboundSetHealthPacket
                || packet instanceof ClientboundGameEventPacket
                || packet instanceof ClientboundSetDefaultSpawnPositionPacket
                || packet instanceof ClientboundLoginPacket
                || packet instanceof ServerboundAcceptTeleportationPacket
                || packet instanceof ServerboundClientCommandPacket
                || packet instanceof ServerboundPlayerLoadedPacket) {
            return Relevance.KEY;
        }

        if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
            return isSelf(sync.id()) ? Relevance.KEY : Relevance.OTHER;
        }
        if (packet instanceof ClientboundTeleportEntityPacket teleport) {
            return isSelf(teleport.id()) ? Relevance.KEY : Relevance.OTHER;
        }

        return Relevance.OTHER;
    }

    public static String describe(Packet<?> packet) {
        if (packet instanceof ClientboundPlayerCombatKillPacket kill) {
            return pad("PlayerCombatKill") + "entity=" + kill.playerId() + self(kill.playerId())
                    + " reason=\"" + flatten(kill.message() == null ? "" : kill.message().getString()) + "\""
                    + " clientPos=" + clientPos();
        }

        if (packet instanceof ClientboundRespawnPacket respawn) {
            CommonPlayerSpawnInfo info = respawn.commonPlayerSpawnInfo();
            return pad("Respawn") + "dim=" + info.dimension().identifier()
                    + " gameType=" + info.gameType()
                    + " dataToKeep=0x" + Integer.toHexString(respawn.dataToKeep() & 0xFF)
                    + " lastDeath=" + globalPos(info.lastDeathLocation());
        }

        if (packet instanceof ClientboundPlayerPositionPacket position) {
            return pad("PlayerPosition") + "id=" + position.id()
                    + " " + change(position.change(), position.relatives());
        }

        if (packet instanceof ClientboundSetHealthPacket health) {
            return pad("SetHealth") + String.format(Locale.ROOT, "hp=%.2f food=%d sat=%.2f",
                    health.getHealth(), health.getFood(), health.getSaturation());
        }

        if (packet instanceof ClientboundGameEventPacket event) {
            return pad("GameEvent") + "type=" + gameEventName(event.getEvent())
                    + String.format(Locale.ROOT, " param=%.2f", event.getParam());
        }

        if (packet instanceof ClientboundSetDefaultSpawnPositionPacket spawn) {
            LevelData.RespawnData data = spawn.respawnData();
            return pad("SetDefaultSpawn") + "dim=" + data.dimension().identifier()
                    + " pos=" + data.pos().toShortString()
                    + String.format(Locale.ROOT, " yaw=%.1f pitch=%.1f", data.yaw(), data.pitch());
        }

        if (packet instanceof ClientboundEntityPositionSyncPacket sync) {
            return pad("EntityPosSync") + "entity=" + sync.id() + self(sync.id())
                    + " onGround=" + sync.onGround()
                    + " " + change(sync.values(), Set.of());
        }

        if (packet instanceof ClientboundTeleportEntityPacket teleport) {
            return pad("TeleportEntity") + "entity=" + teleport.id() + self(teleport.id())
                    + " onGround=" + teleport.onGround()
                    + " " + change(teleport.change(), teleport.relatives());
        }

        if (packet instanceof ClientboundLoginPacket login) {
            return pad("Login") + "entity=" + login.playerId()
                    + " dim=" + login.commonPlayerSpawnInfo().dimension().identifier();
        }

        if (packet instanceof ServerboundAcceptTeleportationPacket accept) {
            return pad("AcceptTeleport") + "id=" + accept.getId() + " clientPos=" + clientPos();
        }

        if (packet instanceof ServerboundClientCommandPacket command) {
            return pad("ClientCommand") + "action=" + command.getAction();
        }

        if (packet instanceof ServerboundPlayerLoadedPacket) {

            return pad("PlayerLoaded") + "(client reports chunks loaded)";
        }

        if (packet instanceof ServerboundMovePlayerPacket move) {
            StringBuilder text = new StringBuilder(pad("MovePlayer"));
            text.append(move.getClass().getSimpleName());
            if (move.hasPosition()) {
                text.append(String.format(Locale.ROOT, " pos=(%.3f, %.3f, %.3f)",
                        move.getX(0.0), move.getY(0.0), move.getZ(0.0)));
            }
            if (move.hasRotation()) {
                text.append(String.format(Locale.ROOT, " rot=(%.1f, %.1f)",
                        move.getYRot(0.0f), move.getXRot(0.0f)));
            }
            return text.append(" onGround=").append(move.isOnGround()).toString();
        }

        return pad(packet.getClass().getSimpleName());
    }

    private static String change(PositionMoveRotation move, Set<Relative> relatives) {
        Vec3 raw = move.position();
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
                "raw=(%.3f, %.3f, %.3f) rot=(%.1f, %.1f) relatives=%s",
                raw.x, raw.y, raw.z, move.yRot(), move.xRot(),
                relatives.isEmpty() ? "none" : relatives));

        LocalPlayer player = player();
        if (player != null) {
            Vec3 absolute = relatives.isEmpty() ? raw : PositionMoveRotation
                    .calculateAbsolute(PositionMoveRotation.of(player), move, relatives)
                    .position();
            if (!relatives.isEmpty()) {
                text.append(String.format(Locale.ROOT, " absolute=(%.3f, %.3f, %.3f)",
                        absolute.x, absolute.y, absolute.z));
            }

            text.append(String.format(Locale.ROOT, " deltaFromClient=%.3f",
                    player.position().distanceTo(absolute)));
        }
        return text.toString();
    }

    private static String clientPos() {
        LocalPlayer player = player();
        if (player == null) return "(no player)";
        return String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", player.getX(), player.getY(), player.getZ());
    }

    private static String globalPos(Optional<GlobalPos> pos) {
        return pos.map(value -> value.dimension().identifier() + " " + value.pos().toShortString())
                .orElse("none");
    }

    private static boolean isSelf(int entityId) {
        LocalPlayer player = player();
        return player != null && player.getId() == entityId;
    }

    private static String self(int entityId) {
        return isSelf(entityId) ? " (SELF)" : "";
    }

    private static LocalPlayer player() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null ? null : mc.player;
    }

    private static String pad(String name) {
        return String.format(Locale.ROOT, "%-22s ", name);
    }

    private static String flatten(String text) {
        return text.replace('\n', ' ').replace('\r', ' ');
    }

    private static String gameEventName(ClientboundGameEventPacket.Type type) {
        if (type == ClientboundGameEventPacket.NO_RESPAWN_BLOCK_AVAILABLE) return "NO_RESPAWN_BLOCK_AVAILABLE";
        if (type == ClientboundGameEventPacket.START_RAINING) return "START_RAINING";
        if (type == ClientboundGameEventPacket.STOP_RAINING) return "STOP_RAINING";
        if (type == ClientboundGameEventPacket.CHANGE_GAME_MODE) return "CHANGE_GAME_MODE";
        if (type == ClientboundGameEventPacket.WIN_GAME) return "WIN_GAME";
        if (type == ClientboundGameEventPacket.DEMO_EVENT) return "DEMO_EVENT";
        if (type == ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND) return "PLAY_ARROW_HIT_SOUND";
        if (type == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) return "RAIN_LEVEL_CHANGE";
        if (type == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE) return "THUNDER_LEVEL_CHANGE";
        if (type == ClientboundGameEventPacket.PUFFER_FISH_STING) return "PUFFER_FISH_STING";
        if (type == ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT) return "GUARDIAN_ELDER_EFFECT";
        if (type == ClientboundGameEventPacket.IMMEDIATE_RESPAWN) return "IMMEDIATE_RESPAWN";
        if (type == ClientboundGameEventPacket.LIMITED_CRAFTING) return "LIMITED_CRAFTING";
        if (type == ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START) return "LEVEL_CHUNKS_LOAD_START";
        return "unknown";
    }
}
