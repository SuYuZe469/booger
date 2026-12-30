package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import studio.booger.util.render.Layers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;

public class TracersModule extends Module {
    public final Setting<Boolean> item = bool("Item", false);
    public final Setting<Color> itemColor = color("ItemColor", 255, 255, 255, 100);
    public final Setting<Boolean> player = bool("Player", true);
    public final Setting<Color> playerColor = color("PlayerColor", 255, 255, 255, 100);
    public final Setting<Boolean> chest = bool("Chest", false);
    public final Setting<Color> chestColor = color("ChestColor", 255, 255, 255, 100);
    public final Setting<Boolean> enderChest = bool("EnderChest", false);
    public final Setting<Color> enderChestColor = color("EnderChestColor", 255, 100, 255, 100);
    public final Setting<Boolean> shulkerBox = bool("ShulkerBox", false);
    public final Setting<Color> shulkerBoxColor = color("ShulkerBoxColor", 15, 255, 255, 100);
    public final Setting<Boolean> donkey = bool("Donkey", true);
    public final Setting<Color> donkeyColor = color("DonkeyColor", 139, 90, 43, 100);
    public final Setting<Boolean> netherPortal = bool("NetherPortal", true);
    public final Setting<Color> netherPortalColor = color("NetherPortalColor", 150, 50, 250, 100);

    private final Set<BlockPos> portals = new HashSet<>();
    private int lastScanAge = -1;

    public TracersModule() {
        super("Tracers", "Draws lines to nearby items, players and storage", Category.RENDER);

        itemColor.setParent(item);
        itemColor.setVisibility(v -> item.getValue() && item.isExpanded());
        playerColor.setParent(player);
        playerColor.setVisibility(v -> player.getValue() && player.isExpanded());
        chestColor.setParent(chest);
        chestColor.setVisibility(v -> chest.getValue() && chest.isExpanded());
        enderChestColor.setParent(enderChest);
        enderChestColor.setVisibility(v -> enderChest.getValue() && enderChest.isExpanded());
        shulkerBoxColor.setParent(shulkerBox);
        shulkerBoxColor.setVisibility(v -> shulkerBox.getValue() && shulkerBox.isExpanded());
        donkeyColor.setParent(donkey);
        donkeyColor.setVisibility(v -> donkey.getValue() && donkey.isExpanded());
        netherPortalColor.setParent(netherPortal);
        netherPortalColor.setVisibility(v -> netherPortal.getValue() && netherPortal.isExpanded());
    }

    @Oa7hExclude
    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;
        mc.options.bobView().set(false);

        if (item.getValue() || player.getValue() || donkey.getValue()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof ItemEntity && item.getValue()) {
                    drawLine(event, entity.position(), itemColor.getValue());
                } else if (entity instanceof Player && player.getValue() && entity != mc.player) {
                    drawLine(event, entity.position(), playerColor.getValue());
                } else if ((entity instanceof Donkey || entity instanceof Mule) && donkey.getValue()) {
                    drawLine(event, entity.position(), donkeyColor.getValue());
                }
            }
        }

        for (BlockEntity blockEntity : tileEntities()) {
            if (blockEntity instanceof ChestBlockEntity && chest.getValue()) {
                drawLine(event, Vec3.atCenterOf(blockEntity.getBlockPos()), chestColor.getValue());
            } else if (blockEntity instanceof EnderChestBlockEntity && enderChest.getValue()) {
                drawLine(event, Vec3.atCenterOf(blockEntity.getBlockPos()), enderChestColor.getValue());
            } else if (blockEntity instanceof ShulkerBoxBlockEntity && shulkerBox.getValue()) {
                drawLine(event, Vec3.atCenterOf(blockEntity.getBlockPos()), shulkerBoxColor.getValue());
            }
        }

        if (netherPortal.getValue()) {
            if (mc.player.tickCount % 40 == 0 && mc.player.tickCount != lastScanAge) {
                lastScanAge = mc.player.tickCount;
                portals.clear();
                BlockPos playerPos = mc.player.blockPosition();
                int r = 32;
                for (int x = -r; x <= r; x++) {
                    for (int y = -r; y <= r; y++) {
                        for (int z = -r; z <= r; z++) {
                            BlockPos pos = playerPos.offset(x, y, z);
                            if (mc.level.getBlockState(pos).is(Blocks.NETHER_PORTAL)) {
                                portals.add(pos.immutable());
                            }
                        }
                    }
                }
            }
            for (BlockPos pos : portals) {
                drawLine(event, Vec3.atCenterOf(pos), netherPortalColor.getValue());
            }
        }
    }

    @Oa7hExclude
    private Set<BlockEntity> tileEntities() {
        Set<BlockEntity> result = new HashSet<>();
        int radius = Math.max(2, Math.min(mc.options.getEffectiveRenderDistance(), 32));
        ChunkPos center = mc.player.chunkPosition();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(
                        center.x + dx, center.z + dz, ChunkStatus.FULL, false);
                if (chunk == null || chunk.isEmpty()) continue;
                result.addAll(chunk.getBlockEntities().values());
            }
        }
        return result;
    }

    @Oa7hExclude
    private void drawLine(Render3DEvent event, Vec3 pos, Color color) {
        float delta = event.getDelta();
        Vec3 camera = mc.getEntityRenderDispatcher().camera.position();
        Vec3 start = camera.add(Vec3.directionFromRotation(
                mc.player.getXRot(delta), mc.player.getYRot(delta)).scale(0.2));

        BufferBuilder buffer = Tesselator.getInstance().begin(
                VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH);
        PoseStack.Pose pose = event.getMatrix().last();
        int argb = color.getRGB();
        float nx = (float) (start.x - pos.x);
        float ny = (float) (start.y - pos.y);
        float nz = (float) (start.z - pos.z);
        buffer.addVertex(pose, (float) (pos.x - camera.x), (float) (pos.y - camera.y), (float) (pos.z - camera.z))
                .setColor(argb).setNormal(pose, nx, ny, nz).setLineWidth(1.0f);
        buffer.addVertex(pose, (float) (start.x - camera.x), (float) (start.y - camera.y), (float) (start.z - camera.z))
                .setColor(argb).setNormal(pose, nx, ny, nz).setLineWidth(1.0f);
        Layers.lines().draw(buffer.buildOrThrow());
    }
}
