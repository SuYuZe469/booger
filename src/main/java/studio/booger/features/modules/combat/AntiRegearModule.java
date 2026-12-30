package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.platform.InputConstants;
import studio.booger.Booger;
import studio.booger.event.impl.RunGameLoopEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.MessageSignatures;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.lwjgl.glfw.GLFW;

public class AntiRegearModule extends Module {
    public static AntiRegearModule INSTANCE;

    public enum Mode { StealMine, Throw }
    public enum Rotate { SILENT, NONE }
    public enum CalcMode { TICK, FRAME }
    public enum ThrowDirection { VIEW, FEET }

    public final Setting<Mode> mode = mode("Mode", Mode.Throw);
    public final Setting<ThrowDirection> throwDir = mode("ThrowDir", ThrowDirection.VIEW);
    public final Setting<CalcMode> calcMode = mode("CalcMode", CalcMode.FRAME);
    public final Setting<Rotate> rotate = mode("Rotate", Rotate.SILENT);
    public final Setting<Double> range = num("Range", 5.0, 2.0, 6.0, 0.1);
    public final Setting<Double> safeRange = num("SafeRange", 1.0, 0.0, 6.0, 0.1);
    public final Setting<Double> enemyRange = num("EnemyRange", 10.0, 3.0, 20.0, 0.5);
    public final Setting<Integer> stealThreshold = num("StealThreshold", 13, 0, 5000, 50);
    public final Setting<Boolean> eatPause = bool("EatPause", true);
    public final Setting<Double> pauseHealth = num("PauseHealth", -1.0, -1.0, 36.0, 0.5);

    public final Setting<Boolean> protectSelf = bool("ProtectSelf", true);
    public final Setting<Long> protectTime = num("ProtectTime", 4000L, 0L, 15000L, 100L);
    public final Setting<Boolean> protectFriend = bool("ProtectFriend", true);

    private static final Vec3[] FACE_SAMPLE_OFFSETS = new Vec3[] {
            Vec3.ZERO,
            new Vec3(0.18, 0.0, 0.0), new Vec3(-0.18, 0.0, 0.0),
            new Vec3(0.0, 0.18, 0.0), new Vec3(0.0, -0.18, 0.0),
            new Vec3(0.0, 0.0, 0.18), new Vec3(0.0, 0.0, -0.18)
    };

    private final Map<Integer, Item> targetKit = new HashMap<>();
    private final Set<BlockPos> processedBoxes = ConcurrentHashMap.newKeySet();
    private final Set<BlockPos> selfPlacedShulkers = ConcurrentHashMap.newKeySet();

    private final Timer actionTimer = new Timer();
    private final Timer openWaitTimer = new Timer();

    private BlockPos currentTarget;
    private boolean openedByModule;
    private boolean closeRequested;
    private boolean receivedItems;
    public boolean silentScreenActive;
    private long autoRegearLastActive;
    private long lastFrameTime = 0L;

    public AntiRegearModule() {
        super("AntiRegear", "Instantly destroys or loots enemy supply boxes.", Category.COMBAT);
        INSTANCE = this;
        stealThreshold.setVisibility(v -> mode.getValue() == Mode.StealMine);
        pauseHealth.setParent(eatPause);
        pauseHealth.description("-1 pauses whenever eating; otherwise pauses while eating below this health (excluding absorption).");
    }

    public static boolean shouldSilenceContainerScreen() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.silentScreenActive;
    }

    public static boolean shouldKeepMouseCaptured() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.silentScreenActive;
    }

    @Override
    public void onEnable() {
        resetState();
        if (mode.getValue() == Mode.StealMine && !loadKit()) {
            Command.sendMessage("{red} [AntiRegear] AutoRegear Kit not found!", MessageSignatures.FAIL);
        }
    }

    @Override
    public void onDisable() {

        if (openedByModule) {
            forceCloseContainer();
        }
        resetState();
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()) return;
        if (event.getPacket() instanceof ServerboundUseItemOnPacket packet) {
            if (isHoldingShulker(packet.getHand())) {
                BlockHitResult hit = packet.getHitResult();
                BlockPos pos = mc.level.getBlockState(hit.getBlockPos()).canBeReplaced() ?
                        hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
                selfPlacedShulkers.add(pos.immutable());
            }
        }
    }

    @Subscribe
    public void onRunGameLoop(RunGameLoopEvent.Pre event) {
        if (calcMode.getValue() != CalcMode.FRAME) return;
        if (nullCheck() || mc.gameMode == null) return;

        long now = System.currentTimeMillis();
        if (now - lastFrameTime < 2L) return;
        lastFrameTime = now;
        runLogicCycle();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (calcMode.getValue() != CalcMode.TICK) return;
        if (nullCheck() || mc.gameMode == null) return;
        runLogicCycle();
    }

    private void runLogicCycle() {

        if (closeRequested) {
            haltOperation();
            return;
        }
        if (shouldEatPause()) {
            haltOperation();
            return;
        }

        if (protectSelf.getValue() && isAutoRegearActive()) {
            haltOperation();
            return;
        }

        if (openedByModule) {
            silentScreenActive = true;
            if (mc.player.containerMenu instanceof ShulkerBoxMenu) {
                handleInsideContainer(mc.player.containerMenu);
            } else if (openWaitTimer.passedMs(2000)) {
                resetSearch();
            }
            return;
        }

        if (mc.screen != null || mc.player.containerMenu != mc.player.inventoryMenu) return;
        BlockPos box = findTargetBox();
        if (box == null) return;
        if (mode.getValue() == Mode.Throw && !hasEnemyNearby()) return;

        currentTarget = box;
        openBlockInstantly(box);
    }

    private void openBlockInstantly(BlockPos pos) {
        BlockHitResult bestHit = findBestInteraction(pos);
        if (bestHit == null) {
            bestHit = new BlockHitResult(Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0), Direction.UP, pos, false);
        }

        BlockHitResult finalHit = bestHit;
        Runnable packetAction = () -> {
            openedByModule = true;
            silentScreenActive = true;
            closeRequested = false;
            receivedItems = false;
            openWaitTimer.reset();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, finalHit);
            mc.player.swing(InteractionHand.MAIN_HAND, false);
        };

        if (rotate.getValue() == Rotate.SILENT && Booger.rotationManager != null) {
            Booger.rotationManager.silent(Angles.pos(finalHit.getLocation()), packetAction);
        } else {
            packetAction.run();
        }
    }

    private void handleInsideContainer(AbstractContainerMenu menu) {
        if (isContainerActuallyEmpty(menu)) {

            if (receivedItems || openWaitTimer.passedMs(1000)) finishBox(currentTarget);
            return;
        }
        receivedItems = true;

        long delay = AutoRegearModule.INSTANCE != null ? AutoRegearModule.INSTANCE.regearDelay.getValue() : 50L;
        if (!actionTimer.passedMs(delay)) return;

        boolean didWork = false;

        if (mode.getValue() == Mode.Throw) {
            didWork = doThrowWork(menu);
        } else if (mode.getValue() == Mode.StealMine) {
            if (calculateMissingScore() >= stealThreshold.getValue()) {
                didWork = doStealWork(menu);
            }
        }

        actionTimer.reset();

        if (!didWork || isContainerActuallyEmpty(menu)) {
            finishBox(currentTarget);
        }
    }

    private boolean doThrowWork(AbstractContainerMenu menu) {
        List<SpillCandidate> spillPlan = new ArrayList<>();
        int size = Math.min(27, menu.slots.size());

        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (stack.isEmpty()) continue;
            spillPlan.add(new SpillCandidate(slot, getSpillPriority(stack)));
        }

        if (spillPlan.isEmpty()) return false;
        spillPlan.sort(Comparator.comparingInt(c -> c.priority));

        int maxActions = AutoRegearModule.INSTANCE != null ? AutoRegearModule.INSTANCE.perAction.getValue() : 4;
        final int[] actions = new int[]{0};

        Runnable throwAction = () -> {
            for (SpillCandidate candidate : spillPlan) {
                if (actions[0] >= maxActions) break;
                click(menu, candidate.slot, 1, ClickType.THROW);
                actions[0]++;
            }
        };

        if (throwDir.getValue() == ThrowDirection.FEET && Booger.rotationManager != null) {
            Booger.rotationManager.silent(Angles.pos(mc.player.position()), throwAction);
        } else {
            throwAction.run();
        }

        return true;
    }

    private boolean doStealWork(AbstractContainerMenu menu) {
        int maxActions = AutoRegearModule.INSTANCE != null ? AutoRegearModule.INSTANCE.perAction.getValue() : 2;
        int actions = 0;
        for (int i = 0; i < maxActions; i++) {
            if (!stealNextItem(menu)) break;
            actions++;
        }
        return actions > 0;
    }

    private boolean stealNextItem(AbstractContainerMenu menu) {
        for (Map.Entry<Integer, Item> entry : targetKit.entrySet()) {
            int targetRawSlot = entry.getKey();
            Item desired = entry.getValue();
            if (targetRawSlot < 0 || targetRawSlot >= 36 || desired == Items.AIR) continue;

            int playerSlot = toShulkerPlayerSlot(targetRawSlot);
            ItemStack current = menu.getSlot(playerSlot).getItem();

            if (itemsMatch(current.getItem(), desired) && (!current.isStackable() || current.getCount() >= current.getMaxStackSize())) {
                continue;
            }

            int source = findInShulker(menu, desired);
            if (source == -1) continue;

            click(menu, source, 0, ClickType.PICKUP);
            click(menu, playerSlot, 0, ClickType.PICKUP);
            if (!menu.getCarried().isEmpty()) click(menu, source, 0, ClickType.PICKUP);
            return true;
        }
        return false;
    }

    private void finishBox(BlockPos pos) {
        if (openedByModule) {
            forceCloseContainer();
        }

        if (pos != null && isShulker(pos)) {
            processedBoxes.add(pos.immutable());
            if (SpeedMineModule.INSTANCE != null && SpeedMineModule.INSTANCE.isEnabled()) {
                SpeedMineModule.INSTANCE.mine(pos);
            } else if (mc.gameMode != null) {
                mc.gameMode.startDestroyBlock(pos, Direction.UP);
            }
        }
        resetSearch();
    }

    private BlockPos findTargetBox() {
        BlockPos origin = mc.player.blockPosition();
        int r = (int) Math.ceil(range.getValue());
        double maxDistSq = range.getValue() * range.getValue();
        double safeDistSq = safeRange.getValue() * safeRange.getValue();
        BlockPos best = null;
        double bestDist = maxDistSq;

        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = origin.offset(x, y, z);

                    if (!isShulker(pos) || processedBoxes.contains(pos) || selfPlacedShulkers.contains(pos)) continue;
                    if (!mc.level.getBlockState(pos.above()).canBeReplaced()) continue;

                    if (AutoRegearModule.INSTANCE != null && pos.equals(AutoRegearModule.INSTANCE.placePos)) continue;
                    if (protectFriend.getValue() && isFriendNear(pos)) continue;

                    double d = mc.player.distanceToSqr(Vec3.atCenterOf(pos));
                    if (d < safeDistSq) continue;

                    if (d <= bestDist) {
                        bestDist = d;
                        best = pos.immutable();
                    }
                }
            }
        }
        return best;
    }

    private BlockHitResult findBestInteraction(BlockPos pos) {
        Vec3 eyePos = mc.player.getEyePosition();
        BlockHitResult visible = null;
        BlockHitResult hidden = null;
        double minVisDist = Double.MAX_VALUE;
        double minHidDist = Double.MAX_VALUE;

        for (Direction side : Direction.values()) {
            Vec3 faceCenter = Vec3.atCenterOf(pos).add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
            for (Vec3 offset : FACE_SAMPLE_OFFSETS) {
                Vec3 hitPos = clampToFace(faceCenter.add(offset), pos, side);
                double distance = eyePos.distanceToSqr(hitPos);

                boolean faceVisible = isFaceVisible(pos, side, hitPos);
                BlockHitResult result = new BlockHitResult(hitPos, side, pos, false);

                if (faceVisible) {
                    if (distance < minVisDist) {
                        minVisDist = distance;
                        visible = result;
                    }
                } else {
                    if (distance < minHidDist) {
                        minHidDist = distance;
                        hidden = result;
                    }
                }
            }
        }
        return visible != null ? visible : hidden;
    }

    private Vec3 clampToFace(Vec3 hitPos, BlockPos pos, Direction side) {
        double minX = pos.getX() + 0.08, maxX = pos.getX() + 0.92;
        double minY = pos.getY() + 0.08, maxY = pos.getY() + 0.92;
        double minZ = pos.getZ() + 0.08, maxZ = pos.getZ() + 0.92;

        double x = Mth.clamp(hitPos.x, minX, maxX);
        double y = Mth.clamp(hitPos.y, minY, maxY);
        double z = Mth.clamp(hitPos.z, minZ, maxZ);

        return switch (side) {
            case DOWN -> new Vec3(x, pos.getY(), z);
            case UP -> new Vec3(x, pos.getY() + 1.0, z);
            case NORTH -> new Vec3(x, y, pos.getZ());
            case SOUTH -> new Vec3(x, y, pos.getZ() + 1.0);
            case WEST -> new Vec3(pos.getX(), y, z);
            case EAST -> new Vec3(pos.getX() + 1.0, y, z);
        };
    }

    private boolean isFaceVisible(BlockPos pos, Direction side, Vec3 hitPos) {
        if (mc.level == null || mc.player == null) return false;
        ClipContext context = new ClipContext(mc.player.getEyePosition(), hitPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player);
        BlockHitResult result = mc.level.clip(context);
        return result.getType() == HitResult.Type.BLOCK && result.getBlockPos().equals(pos) && result.getDirection() == side;
    }

    private int getSpillPriority(ItemStack stack) {
        if (stack.getItem() == Items.TOTEM_OF_UNDYING) return 1;
        if (stack.getItem() == Items.ENDER_PEARL) return 2;
        if (stack.getItem() == Items.OBSIDIAN) return 3;
        if (stack.getItem() == Items.END_CRYSTAL) return 4;
        if (stack.getItem() == Items.GOLDEN_APPLE || stack.getItem() == Items.ENCHANTED_GOLDEN_APPLE) return 5;
        return 10;
    }

    private static class SpillCandidate {
        int slot;
        int priority;
        SpillCandidate(int slot, int priority) {
            this.slot = slot; this.priority = priority;
        }
    }

    private void haltOperation() {
        if (openedByModule) {
            if (mc.player != null && mc.player.containerMenu == mc.player.inventoryMenu
                    && !openWaitTimer.passedMs(2000)) {
                closeRequested = true;
                return;
            }
            forceCloseContainer();
        }
        resetSearch();
    }

    private void resetSearch() {
        currentTarget = null;
        openedByModule = false;
        silentScreenActive = false;
        closeRequested = false;
        receivedItems = false;
    }
    private void resetState() { targetKit.clear(); processedBoxes.clear(); selfPlacedShulkers.clear(); resetSearch(); }

    private void forceCloseContainer() {
        if (openedByModule && mc.player != null && mc.player.containerMenu instanceof ShulkerBoxMenu) {
            mc.player.closeContainer();
        }
    }

    private boolean shouldEatPause() {
        if (!eatPause.getValue()) return false;
        double threshold = pauseHealth.getValue();
        if (threshold != -1.0 && mc.player.getHealth() >= threshold) return false;
        if (mc.player.isUsingItem() && mc.player.getUseItem().has(DataComponents.FOOD)) return true;

        if (!mc.player.getMainHandItem().has(DataComponents.FOOD)
                && !mc.player.getOffhandItem().has(DataComponents.FOOD)) return false;
        if (mc.options.keyUse.isDown()) return true;
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mc.options.keyUse);
        long window = mc.getWindow().handle();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != GLFW.GLFW_KEY_UNKNOWN
                && GLFW.glfwGetKey(window, key.getValue()) == GLFW.GLFW_PRESS;
    }

    private boolean isContainerActuallyEmpty(AbstractContainerMenu menu) {
        int size = Math.min(27, menu.slots.size());
        for (int i = 0; i < size; i++) if (!menu.getSlot(i).getItem().isEmpty()) return false;
        return true;
    }

    private boolean isShulker(BlockPos pos) {
        return pos != null && mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock;
    }

    private boolean isHoldingShulker(InteractionHand hand) {
        ItemStack stack = mc.player.getItemInHand(hand);
        return stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    private void click(AbstractContainerMenu menu, int slot, int button, ClickType type) {
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
    }

    private boolean hasEnemyNearby() {
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            if (mc.player.distanceToSqr(p) <= enemyRange.getValue() * enemyRange.getValue()) return true;
        }
        return false;
    }

    private boolean isFriendNear(BlockPos pos) {
        if (Booger.friendManager == null) return false;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || !Booger.friendManager.isFriend(p)) continue;
            if (p.distanceToSqr(Vec3.atCenterOf(pos)) <= 16.0) return true;
        }
        return false;
    }

    private boolean isAutoRegearActive() {
        if (AutoRegearModule.INSTANCE == null) return false;

        boolean autoRegearBusy = AutoRegearModule.INSTANCE.isEnabled() && AutoRegearModule.INSTANCE.placePos != null;

        if (autoRegearBusy) {
            autoRegearLastActive = System.currentTimeMillis();
            return true;
        }

        return System.currentTimeMillis() - autoRegearLastActive < protectTime.getValue();
    }

    private int findInShulker(AbstractContainerMenu menu, Item desired) {
        for (int slot = 0; slot < 27; slot++) if (itemsMatch(menu.getSlot(slot).getItem().getItem(), desired)) return slot;
        return -1;
    }

    private static int toShulkerPlayerSlot(int rawSlot) { return rawSlot < 9 ? 54 + rawSlot : 27 + rawSlot - 9; }
    private static boolean itemsMatch(Item a, Item b) {
        if (a == b) return true;
        return (a == Items.PISTON || a == Items.STICKY_PISTON) && (b == Items.PISTON || b == Items.STICKY_PISTON);
    }

    private boolean loadKit() {
        targetKit.clear();
        String name = AutoRegearModule.INSTANCE != null ? AutoRegearModule.INSTANCE.kitName.getValue() : "default";
        Path path = AutoRegearModule.getKitPath(name);
        if (path == null || !Files.isRegularFile(path)) return false;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length < 3) continue;
                int slot = Integer.parseInt(parts[0].trim());
                if (slot < 0 || slot > 39) continue;
                Identifier id = Identifier.parse(parts[1].trim() + ":" + parts[2].trim());
                Item item = BuiltInRegistries.ITEM.get(id).map(Holder.Reference::value).orElse(Items.AIR);
                if (item != Items.AIR) targetKit.put(slot, item);
            }
            return !targetKit.isEmpty();
        } catch (Exception ignored) { return false; }
    }

    private int calculateMissingScore() {
        int totalMissing = 0;
        for (Map.Entry<Integer, Item> entry : targetKit.entrySet()) {
            int slot = entry.getKey();
            Item wanted = entry.getValue();
            if (slot < 0 || slot >= 36 || wanted == Items.AIR) continue;
            ItemStack present = mc.player.getInventory().getItem(slot);
            if (!itemsMatch(present.getItem(), wanted)) totalMissing += 1;
        }
        return totalMissing;
    }
}
