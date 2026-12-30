package studio.booger.features.modules.misc;

import com.mojang.blaze3d.vertex.PoseStack;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.MessageSignatures;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Bind;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.crypto.spec.SecretKeySpec;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PunctuationModule extends Module {
    public static PunctuationModule INSTANCE;

    private static final int NONCE_LENGTH = 8;
    private static final int PAYLOAD_LENGTH = 15;
    private static final byte MARK_ENEMY = 0x01;
    private static final Pattern MARK_PATTERN = Pattern.compile(
            "EnemyHere\\{(-?\\d+),(-?\\d+),(-?\\d+),(-?\\d+)\\}");
    private static final Pattern SENDER_PATTERN = Pattern.compile("<(.*?)>");

    public enum SendMode {
        Public,
        Single,
        Friend
    }

    public final Setting<Boolean> sound = bool("Sound", true);
    public final Setting<Double> clearTime = num("ClearTime", 10.0, 0.0, 100.0, 0.1);
    public final Setting<Color> color = color("Color", 79, 219, 208, 100);
    public final Setting<Bind> enemySpot = key("EnemySpot", Bind.none());
    public final Setting<String> encryptKey = str("EncryptKey", "IDKWTFTHIS");
    public final Setting<SendMode> sendMode = mode("SendMode", SendMode.Public);
    public final Setting<String> singleName = str("SingleName", "TargetPlayer");
    public final Setting<Double> friendDelay = num("FriendDelay", 1.0, 0.1, 10.0, 0.1);

    public final Map<String, Spot> waypoints = new ConcurrentHashMap<>();

    private final Queue<String> friendQueue = new ConcurrentLinkedQueue<>();
    private String currentPayload = "";
    private long lastFriendSend;
    private boolean enemySpotHeld;

    public PunctuationModule() {
        super("Punctuation", "Shares encrypted coordinate markers with other DiDaHack users.", Category.MISC);
        INSTANCE = this;

        sound.description("Plays a sound when a marker is created or received.");
        clearTime.description("Seconds before a received or local marker expires.");
        color.description("Beam color and the color sent with this marker.");
        enemySpot.description("Marks the block currently under the crosshair.");
        encryptKey.description("Only players using the same key can read marker messages.");
        sendMode.description("Sends the encrypted marker publicly, to one player, or to every online friend.");
        singleName.description("The recipient used by Single mode.");
        friendDelay.description("Delay between direct messages in Friend mode.");

        singleName.setVisibility(value -> sendMode.getValue() == SendMode.Single);
        friendDelay.setVisibility(value -> sendMode.getValue() == SendMode.Friend);
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        waypoints.clear();
        friendQueue.clear();
        currentPayload = "";
        enemySpotHeld = false;
    }

    @Oa7hExclude
    @Override
    public void onTick() {
        if (nullCheck()) return;

        long now = System.currentTimeMillis();
        long lifetime = (long) (clearTime.getValue() * 1_000.0);
        waypoints.values().removeIf(spot -> now - spot.createdAt() >= lifetime);

        boolean held = enemySpot.getValue().isDown();
        if (held && !enemySpotHeld && mc.screen == null) {
            markCrosshair();
        }
        enemySpotHeld = held;

        sendQueuedFriend(now);
    }

    @Oa7hExclude
    @Override
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;

        PoseStack pose = event.getMatrix();
        for (Spot spot : waypoints.values()) {
            BlockPos pos = spot.pos();
            RenderUtil.drawBoxFilled(pose, new AABB(
                    pos.getX() + 0.25, -60.0, pos.getZ() + 0.25,
                    pos.getX() + 0.75, 320.0, pos.getZ() + 0.75
            ), spot.color());
        }
    }

    @Oa7hExclude
    @Override
    public void onRender2D(Render2DEvent event) {
        if (nullCheck()) return;

        for (Spot spot : waypoints.values()) {
            ScreenPoint point = project(spot.pos().getCenter().add(0.0, 1.0, 0.0));
            if (point == null) continue;

            String sender = spot.name().isBlank() ? "Unknown" : spot.name();
            String coordinates = " (" + spot.pos().getX() + ", " + spot.pos().getY() + ", " + spot.pos().getZ() + ")";
            int senderWidth = mc.font.width(sender);
            int totalWidth = senderWidth + mc.font.width(coordinates);

            event.getContext().pose().pushMatrix();
            event.getContext().pose().translate(point.x(), point.y());
            event.getContext().pose().scale(0.5f, 0.5f);
            event.getContext().drawString(mc.font, sender, -totalWidth / 2, -10, 0xFF55FF55, true);
            event.getContext().drawString(mc.font, coordinates, -totalWidth / 2 + senderWidth, -10, 0xFFFFFFFF, true);
            event.getContext().pose().popMatrix();
        }
    }

    @Oa7hExclude
    public boolean receive(String message) {
        if (!isEnabled() || nullCheck() || message == null) return false;

        try {
            String clean = message.replaceAll("\\u00a7[0-9A-FK-ORa-fk-or]", "");
            DecodedMarker marker = findMarker(clean);
            if (marker == null) return false;

            String sender = sender(clean);
            String key = sender.isBlank() ? "marker-" + System.nanoTime() : sender;
            waypoints.put(key, new Spot(sender, marker.pos(), marker.color(), System.currentTimeMillis()));
            playMarkerSound();
            Command.sendMessage("{aqua} %s marked at {white}(%d, %d, %d).", MessageSignatures.GENERAL,
                    sender.isBlank() ? "Unknown" : sender, marker.pos().getX(), marker.pos().getY(), marker.pos().getZ());
            return true;
        } catch (RuntimeException ignored) {

            return false;
        }
    }

    public String Encrypt(String value) {
        try {
            Matcher matcher = MARK_PATTERN.matcher(value);
            if (!matcher.find()) return null;

            byte[] payload = new byte[PAYLOAD_LENGTH];
            payload[0] = MARK_ENEMY;
            putInt(payload, 1, Integer.parseInt(matcher.group(1)));
            putShort(payload, 5, (short) Integer.parseInt(matcher.group(2)));
            putInt(payload, 7, Integer.parseInt(matcher.group(3)));
            putInt(payload, 11, Integer.parseInt(matcher.group(4)));

            byte[] nonce = new byte[NONCE_LENGTH];
            new SecureRandom().nextBytes(nonce);
            byte[] encrypted = xorStream(payload, encryptKey.getValue(), toHex(nonce));
            byte[] wire = new byte[NONCE_LENGTH + encrypted.length];
            System.arraycopy(nonce, 0, wire, 0, NONCE_LENGTH);
            System.arraycopy(encrypted, 0, wire, NONCE_LENGTH, encrypted.length);
            return Base64.getEncoder().encodeToString(wire);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public String Decrypt(String value) {
        DecodedMarker marker = decrypt(value);
        if (marker == null) return null;
        BlockPos pos = marker.pos();
        return "EnemyHere{" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + marker.color().getRGB() + "}";
    }

    @Oa7hExclude
    public static SecretKeySpec getKey(String key) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(Arrays.copyOf(bytes, 16), "AES");
        } catch (Exception ignored) {
            return null;
        }
    }

    @Oa7hExclude
    private void markCrosshair() {
        Entity cameraEntity = mc.getCameraEntity();
        if (cameraEntity == null || mc.getConnection() == null) return;

        HitResult hit = cameraEntity.pick(256.0, 0.0f, false);
        if (!(hit instanceof BlockHitResult blockHit)) return;

        BlockPos pos = blockHit.getBlockPos();
        String payload = Encrypt("EnemyHere{" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + color.getValue().getRGB() + "}");
        if (payload == null) {
            Command.sendMessage("{red} Unable to encrypt Punctuation marker.", MessageSignatures.FAIL);
            return;
        }

        String self = mc.player.getGameProfile().name();
        waypoints.put(self, new Spot(self, pos.immutable(), color.getValue(), System.currentTimeMillis()));
        playMarkerSound();
        Command.sendMessage("{aqua} %s marked at {white}(%d, %d, %d).", MessageSignatures.GENERAL,
                self, pos.getX(), pos.getY(), pos.getZ());

        switch (sendMode.getValue()) {
            case Public -> mc.getConnection().sendChat(payload);
            case Single -> sendSingle(payload, singleName.getValue());
            case Friend -> queueFriends(payload, self);
        }
    }

    @Oa7hExclude
    private void sendSingle(String payload, String name) {
        if (name == null || name.isBlank()) return;
        mc.getConnection().sendCommand("tell " + name.trim() + " " + payload);
    }

    @Oa7hExclude
    private void queueFriends(String payload, String self) {
        friendQueue.clear();
        currentPayload = payload;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (!name.equalsIgnoreCase(self) && Booger.friendManager != null && Booger.friendManager.isFriend(name)) {
                friendQueue.add(name);
            }
        }
        lastFriendSend = 0L;
    }

    @Oa7hExclude
    private void sendQueuedFriend(long now) {
        if (friendQueue.isEmpty() || sendMode.getValue() != SendMode.Friend || mc.getConnection() == null) return;
        if (now - lastFriendSend < (long) (friendDelay.getValue() * 1_000.0)) return;

        String friend = friendQueue.poll();
        if (friend == null) return;
        mc.getConnection().sendCommand("tell " + friend + " " + currentPayload);
        Command.sendMessage("{gray} Marker sent to %s.", MessageSignatures.GENERAL, friend);
        lastFriendSend = now;
    }

    private DecodedMarker findMarker(String text) {
        for (String word : text.split("\\s+")) {
            String candidate = word.replaceAll("[^a-zA-Z0-9+/=]", "");
            if (candidate.length() < 10) continue;
            DecodedMarker marker = decrypt(candidate);
            if (marker != null) return marker;
        }
        return null;
    }

    private DecodedMarker decrypt(String value) {
        try {
            byte[] wire = Base64.getDecoder().decode(value);
            if (wire.length != NONCE_LENGTH + PAYLOAD_LENGTH) return null;

            byte[] nonce = Arrays.copyOf(wire, NONCE_LENGTH);
            byte[] payload = xorStream(Arrays.copyOfRange(wire, NONCE_LENGTH, wire.length),
                    encryptKey.getValue(), toHex(nonce));
            if (payload[0] != MARK_ENEMY) return null;

            BlockPos pos = new BlockPos(getInt(payload, 1), getShort(payload, 5), getInt(payload, 7));
            return new DecodedMarker(pos, new Color(getInt(payload, 11), true));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Oa7hExclude
    private String sender(String message) {
        Matcher matcher = SENDER_PATTERN.matcher(message);
        if (matcher.find()) return matcher.group(1).trim();

        String[] words = message.trim().split("\\s+");
        if (words.length == 0) return "";
        return words[0].replaceAll("[^a-zA-Z0-9_]", "");
    }

    @Oa7hExclude
    private void playMarkerSound() {
        if (sound.getValue() && mc.level != null) {
            mc.level.playLocalSound(mc.player, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
                    100.0f, 1.9f);
        }
    }

    @Oa7hExclude
    private ScreenPoint project(Vec3 world) {
        Camera camera = mc.gameRenderer.getMainCamera();
        if (camera == null || !camera.isInitialized()) return null;

        Vec3 cameraPos = camera.position();
        Vector3f target = new Vector3f((float) (world.x - cameraPos.x), (float) (world.y - cameraPos.y),
                (float) (world.z - cameraPos.z));
        target.rotate(new Quaternionf(camera.rotation()).conjugate());
        if (target.z >= -0.05f) return null;

        float width = mc.getWindow().getGuiScaledWidth();
        float height = mc.getWindow().getGuiScaledHeight();
        if (width <= 0.0f || height <= 0.0f) return null;

        float fovRadians = (float) Math.toRadians(mc.options.fov().get());
        float tanHalfFov = (float) Math.tan(fovRadians * 0.5f);
        float depth = -target.z;
        float x = width * 0.5f + target.x / (depth * tanHalfFov * (width / height)) * width * 0.5f;
        float y = height * 0.5f - target.y / (depth * tanHalfFov) * height * 0.5f;
        return x < -64.0f || x > width + 64.0f || y < -32.0f || y > height + 32.0f ? null : new ScreenPoint(x, y);
    }

    private static byte[] xorStream(byte[] data, String key, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(key.getBytes(StandardCharsets.UTF_8));
            digest.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] block = digest.digest();
            byte[] result = new byte[data.length];
            for (int index = 0; index < data.length; index++) {
                if (index > 0 && index % 32 == 0) {
                    digest.reset();
                    digest.update(block);
                    digest.update((byte) (index / 32));
                    block = digest.digest();
                }
                result[index] = (byte) (data[index] ^ block[index % 32]);
            }
            return result;
        } catch (Exception ignored) {
            return data.clone();
        }
    }

    @Oa7hExclude
    private static void putInt(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) (value >>> 24);
        bytes[offset + 1] = (byte) (value >>> 16);
        bytes[offset + 2] = (byte) (value >>> 8);
        bytes[offset + 3] = (byte) value;
    }

    @Oa7hExclude
    private static void putShort(byte[] bytes, int offset, short value) {
        bytes[offset] = (byte) (value >>> 8);
        bytes[offset + 1] = (byte) value;
    }

    @Oa7hExclude
    private static int getInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) << 24 | (bytes[offset + 1] & 0xFF) << 16
                | (bytes[offset + 2] & 0xFF) << 8 | bytes[offset + 3] & 0xFF;
    }

    @Oa7hExclude
    private static short getShort(byte[] bytes, int offset) {
        return (short) ((bytes[offset] & 0xFF) << 8 | bytes[offset + 1] & 0xFF);
    }

    @Oa7hExclude
    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) builder.append(String.format("%02x", value));
        return builder.toString();
    }

    public record Spot(String name, BlockPos pos, Color color, long createdAt) {
    }

    private record DecodedMarker(BlockPos pos, Color color) {
    }

    private record ScreenPoint(float x, float y) {
    }
}
