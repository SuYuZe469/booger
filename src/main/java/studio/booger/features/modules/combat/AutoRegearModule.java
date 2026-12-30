package studio.booger.features.modules.combat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import studio.booger.Booger;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.MessageSignatures;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.ConfigManager;
import studio.booger.manager.SwitchManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public class AutoRegearModule extends Module {
    public static AutoRegearModule INSTANCE;

    public final Setting<String> kitName = str("KitName", "default");
    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("Swing", SwingMode.PACKET);

    public final Setting<Double> range = num("Range", 3.0, 1.0, 6.0, 0.1);
    public final Setting<Long> regearDelay = num("RegearDelay", 50L, 0L, 1000L, 10L);
    public final Setting<Integer> perAction = num("PerAction", 10, 1, 10, 1);
    public final Setting<Long> openDelay = num("OpenDelay", 200L, 0L, 500L, 10L);
    public final Setting<Long> placeDelay = num("PlaceDelay", 200L, 0L, 500L, 10L);
    public final Setting<Long> enderChestDelay = num("EnderChestDelay", 150L, 0L, 500L, 10L);

    public final Setting<Boolean> place = bool("Place", true);
    public final Setting<Boolean> take = bool("Take", true);
    public final Setting<Boolean> returnExtras = bool("ReturnExtras", true);
    public final Setting<Boolean> regearArmor = bool("RegearArmor", true);
    public final Setting<Boolean> mine = bool("Mine", true);
    public final Setting<Boolean> autoDisable = bool("AutoDisable", true);
    public final Setting<Long> disableTime = num("DisableTime", 500L, 0L, 2000L, 50L);
    public final Setting<Boolean> enderChest = bool("EnderChest", true);
    public final Setting<Boolean> smartSearch = bool("SmartSearch", true);
    public final Setting<Integer> armorCoin = num("ArmorCoin", 1, 1, 5000, 1);
    public final Setting<Integer> weaponCoin = num("WeaponCoin", 10, 1, 5000, 1);
    public final Setting<Integer> regearItemCoin = num("RegearItemCoin", 1, 1, 5000, 1);
    public final Setting<Boolean> silentDisplay = bool("SilentDisplay", true);

    public final Setting<Boolean> antiAntiRegear = bool("AntiAntiRegear", true);

    private State state = State.IDLE;
    public BlockPos placePos;
    private BlockPos openPos;
    private boolean armorPhaseComplete;
    public boolean silentScreenActive;
    private boolean pendingAction;
    private boolean pendingSilentOpen;

    private long lastActionTime;
    private long lastOpenTime;
    private long lastPlaceTime;
    private long timeoutStart;

    private final Map<Integer, Item> targetKit = new HashMap<>();

    public AutoRegearModule() {
        super("AutoRegear", "Automatically regears from shulker boxes / ender chests.", Category.COMBAT);
        INSTANCE = this;
    }

    public static boolean shouldSilenceContainerScreen() {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !INSTANCE.silentDisplay.getValue()) return false;
        if (INSTANCE.silentScreenActive) return true;
        return mc.player != null && ((INSTANCE.state == State.OPENING_SHULKER
                && mc.player.containerMenu instanceof ShulkerBoxMenu)
                || (INSTANCE.state == State.OPENING_ECHEST
                && mc.player.containerMenu instanceof ChestMenu));
    }

    public static boolean shouldKeepMouseCaptured() {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !INSTANCE.silentDisplay.getValue()) return false;
        return shouldSilenceContainerScreen() || INSTANCE.pendingSilentOpen;
    }

    public boolean isWorking() {
        return isEnabled() && state != State.IDLE && state != State.DONE;
    }

    public static Path getKitsDirectory() {
        return FabricLoader.getInstance().getGameDir().resolve("booger").resolve("kits");
    }

    public static Path getKitPath(String name) {
        if (name == null || !name.matches("[\\p{L}\\p{N}_-]+")) return null;
        return getKitsDirectory().resolve(name + ".kit").normalize();
    }

    @Override
    public void onEnable() {
        resetState();
        if (take.getValue() && !loadKit(kitName.getValue())) {
            Command.sendMessage("{red} [AutoRegear] Failed to load kit: %s.kit", MessageSignatures.FAIL,
                    kitName.getValue());
            disable();
            return;
        }

        if (nullCheck()) return;
        BlockPos nearby = findNearbyShulker();
        if (nearby != null) {
            placePos = nearby;
            state = State.OPENING_SHULKER;
        }
    }

    @Override
    public void onDisable() {
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
        resetState();
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();

        for (Setting<?> setting : getSettings()) {
            if ("Enabled".equals(setting.getName())) continue;
            try {
                JsonElement value = object.get(setting.getName());
                if (value != null && !value.isJsonNull()) {
                    ConfigManager.setValueFromJson(this, setting, value);
                }
            } catch (Throwable throwable) {
                Booger.LOGGER.error("Failed to load AutoRegear setting {}", setting.getName(), throwable);
            }
        }

        if (!object.has("Enabled")) return;
        boolean requested = object.get("Enabled").getAsBoolean();
        if (requested && !isEnabled()) enable();
        else if (!requested && isEnabled()) disable();
    }

    private void resetState() {
        state = State.IDLE;
        placePos = null;
        openPos = null;
        armorPhaseComplete = false;
        silentScreenActive = false;
        pendingAction = false;
        pendingSilentOpen = false;
        long now = System.currentTimeMillis();
        lastActionTime = now;
        lastOpenTime = now;
        lastPlaceTime = now;
        timeoutStart = now;
        targetKit.clear();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.gameMode == null) return;

        switch (state) {
            case IDLE -> tickIdle();
            case PLACING_SHULKER -> tickPlacingShulker();
            case OPENING_SHULKER -> tickOpeningShulker();
            case INSIDE_SHULKER -> tickInsideShulker();
            case PLACING_ECHEST -> tickPlacingEchest();
            case OPENING_ECHEST -> tickOpeningEchest();
            case INSIDE_ECHEST -> tickInsideEchest();
            case DONE -> disable();
        }
    }

    private void tickIdle() {
        BlockPos nearby = findNearbyShulker();
        if (nearby != null) {
            placePos = nearby;
            state = State.OPENING_SHULKER;
            return;
        }

        if (place.getValue() && findShulkerInInventory() != -1) {
            state = State.PLACING_SHULKER;
            return;
        }

        if (enderChest.getValue()) {
            BlockPos nearbyEchest = findNearbyEnderChest();
            if (nearbyEchest != null) {
                placePos = nearbyEchest;
                openPos = nearbyEchest;
                state = State.OPENING_ECHEST;
                return;
            }
            if (place.getValue() && findItemInInventory(Items.ENDER_CHEST) != -1) {
                state = State.PLACING_ECHEST;
                return;
            }
        }

        if (autoDisable.getValue()) disable();
    }

    private void tickPlacingShulker() {
        if (pendingAction || elapsed(lastPlaceTime) < placeDelay.getValue()) return;

        BlockPos nearby = findNearbyShulker();
        if (nearby != null) {
            placePos = nearby;
            state = State.OPENING_SHULKER;
            return;
        }
        if (findShulkerInInventory() == -1) {
            state = State.IDLE;
            return;
        }

        PlacementTarget target = findShulkerPlaceTarget();
        if (target == null) return;
        placeItem(target.pos(), target.support(), this::isShulker, () -> {
            placePos = target.pos();
            lastPlaceTime = System.currentTimeMillis();
            state = State.OPENING_SHULKER;
        });
    }

    private void tickOpeningShulker() {
        if (mc.player.containerMenu instanceof ShulkerBoxMenu) {
            silentScreenActive = silentDisplay.getValue();
            pendingSilentOpen = false;
            openPos = placePos;
            state = State.INSIDE_SHULKER;
            return;
        }
        pendingSilentOpen = false;
        if (pendingAction || elapsed(lastOpenTime) < openDelay.getValue() || placePos == null) return;

        BlockPos target = placePos;
        if (!canOpenShulker(target)) {
            if (mine.getValue() && mc.level.getBlockState(target).getBlock() instanceof ShulkerBoxBlock) {
                mineShulker(target);
            }
            placePos = null;
            openPos = null;
            state = State.IDLE;
            return;
        }
        rotateAndRun(target, () -> {
            openBlock(target);
            lastOpenTime = System.currentTimeMillis();
        }, () -> state == State.OPENING_SHULKER && target.equals(placePos));
    }

    private void tickInsideShulker() {
        if (!(mc.player.containerMenu instanceof ShulkerBoxMenu menu)) {
            silentScreenActive = false;
            armorPhaseComplete = false;
            if (mine.getValue() && openPos != null && mc.level.getBlockState(openPos).getBlock() instanceof ShulkerBoxBlock) {
                mineShulker(openPos);
            }
            openPos = null;
            placePos = null;
            lastPlaceTime = System.currentTimeMillis();
            state = autoDisable.getValue() ? State.DONE : State.IDLE;
            return;
        }

        silentScreenActive = silentDisplay.getValue();
        if (!take.getValue()) {
            closeContainer();
            lastPlaceTime = System.currentTimeMillis();
            state = State.DONE;
            return;
        }
        if (elapsed(lastActionTime) < regearDelay.getValue()) return;

        if (regearArmor.getValue() && !armorPhaseComplete) {
            if (processArmorPhase(menu)) {
                touchAction();
                return;
            }
            armorPhaseComplete = true;
        }

        boolean acted = false;
        for (int actions = 0; actions < perAction.getValue(); actions++) {
            boolean action = returnExtras.getValue() && doReturnExtras(menu);
            if (!action) action = doSortInventory(menu);
            if (!action) action = doTakeNeeded(menu);
            if (!action) break;
            acted = true;
        }

        if (acted) {
            touchAction();
        } else if (autoDisable.getValue() && elapsed(timeoutStart) > disableTime.getValue()) {
            closeContainer();
            lastPlaceTime = System.currentTimeMillis();
        }
    }

    private void tickPlacingEchest() {
        if (pendingAction || elapsed(lastPlaceTime) < placeDelay.getValue()) return;

        BlockPos existing = findNearbyEnderChest();
        if (existing != null) {
            placePos = existing;
            openPos = existing;
            state = State.OPENING_ECHEST;
            return;
        }
        if (findItemInInventory(Items.ENDER_CHEST) == -1) {
            state = State.IDLE;
            return;
        }

        BlockPos target = findRandomPlacePos();
        if (target == null) return;
        placeItem(target, stack -> stack.is(Items.ENDER_CHEST), () -> {
            placePos = target;
            openPos = target;
            lastPlaceTime = System.currentTimeMillis();
            state = State.OPENING_ECHEST;
        });
    }

    private void tickOpeningEchest() {
        if (mc.player.containerMenu instanceof ChestMenu) {
            silentScreenActive = silentDisplay.getValue();
            pendingSilentOpen = false;
            state = State.INSIDE_ECHEST;
            return;
        }
        pendingSilentOpen = false;
        if (pendingAction || elapsed(lastOpenTime) < openDelay.getValue()) return;

        BlockPos target = placePos;
        if (target != null && mc.level.getBlockState(target).getBlock() instanceof EnderChestBlock) {
            rotateAndRun(target, () -> {
                openBlock(target);
                lastOpenTime = System.currentTimeMillis();
            }, () -> state == State.OPENING_ECHEST && target.equals(placePos));
            return;
        }

        BlockPos nearby = findNearbyEnderChest();
        if (nearby != null) {
            placePos = nearby;
            openPos = nearby;
            return;
        }
        placePos = null;
        openPos = null;
        state = State.IDLE;
    }

    private void tickInsideEchest() {
        if (!(mc.player.containerMenu instanceof ChestMenu menu)) {
            silentScreenActive = false;
            state = findShulkerInInventory() != -1 ? State.PLACING_SHULKER : State.DONE;
            if (state == State.PLACING_SHULKER) {
                placePos = null;
                openPos = null;
            }
            return;
        }

        silentScreenActive = silentDisplay.getValue();
        if (elapsed(lastActionTime) < enderChestDelay.getValue()) return;

        if (findShulkerInInventory() != -1) {
            closeContainer();
            lastPlaceTime = System.currentTimeMillis();
            return;
        }

        int bestSlot = pickShulkerFromChest(menu);
        if (bestSlot == -1 || !hasEmptyInventorySlot()) {
            closeContainer();
            state = State.DONE;
            return;
        }

        windowClick(menu.containerId, bestSlot, 0, ClickType.QUICK_MOVE);
        touchAction();
    }

    private void placeItem(BlockPos target, Predicate<ItemStack> matcher, Runnable completed) {
        placeItem(target, InteractionUtil.getPlaceSide(target, range.getValue()), matcher, completed);
    }

    private void placeItem(BlockPos target, Direction support, Predicate<ItemStack> matcher, Runnable completed) {
        if (pendingAction || !InteractionUtil.isPlaceable(target, true)) return;
        if (support == null) return;
        if (InteractionUtil.getPlaceSide(target, range.getValue()) != support) return;
        Vec3 hit = InteractionUtil.getPlaceHitVec(target, support);
        if (mc.player.getEyePosition().distanceToSqr(hit) > range.getValue() * range.getValue()) return;

        pendingAction = true;
        Runnable action = () -> {
            try {
                if (!InteractionUtil.isPlaceable(target, true)) return;
                if (InteractionUtil.getPlaceSide(target, range.getValue()) != support) return;
                AntiCheatModule.SwitchMode mode = resolveSwitchMode();
                if (Booger.switchManager == null) return;
                SwitchManager.Lease lease = Booger.switchManager.switchToOwned(matcher, mode, this);
                if (!lease.isUsable()) return;
                try {
                    if (!isHeld(matcher)) return;
                    if (InteractionUtil.place(target, false, InteractionHand.MAIN_HAND, false, support)) {
                        swing(InteractionHand.MAIN_HAND);
                        completed.run();
                    }
                } finally {
                    if (mode == AntiCheatModule.SwitchMode.SILENT || mode == AntiCheatModule.SwitchMode.INVENTORY) {
                        Booger.switchManager.revert(lease);
                    }
                }
            } finally {
                pendingAction = false;
            }
        };

        switch (resolveRotateMode()) {
            case NONE -> action.run();
            case C06 -> Booger.rotationManager.rotateC06(Angles.pos(hit), 8, action);
            case SMOOTH, ONTICK -> Booger.rotationManager.sync(Angles.pos(hit), 8, action,
                    resolveRotateMode().toClientMode(), this,
                    this::isEnabled);
            case DEFAULT -> action.run();
        }
    }

    private void rotateAndRun(BlockPos target, Runnable action, java.util.function.BooleanSupplier validity) {
        if (pendingAction || target == null) return;
        pendingAction = true;
        Runnable wrapped = () -> {
            try {
                if (validity.getAsBoolean()) action.run();
            } finally {
                pendingAction = false;
            }
        };
        switch (resolveRotateMode()) {
            case NONE, DEFAULT -> wrapped.run();
            case C06 -> Booger.rotationManager.rotateC06(Angles.pos(Vec3.atCenterOf(target)), 8, wrapped);
            case SMOOTH, ONTICK -> Booger.rotationManager.sync(Angles.pos(Vec3.atCenterOf(target)), 8, wrapped,
                    resolveRotateMode().toClientMode(), this, this::isEnabled);
        }
    }

    private void openBlock(BlockPos pos) {
        if (mc.gameMode == null || mc.player == null) return;
        pendingSilentOpen = silentDisplay.getValue();
        Vec3 hit = Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0);
        Direction face = mc.level.getBlockState(pos.above()).isAir() ? Direction.UP : Direction.NORTH;
        if (face == Direction.NORTH) hit = Vec3.atCenterOf(pos);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
        swing(InteractionHand.MAIN_HAND);
    }

    private void mineShulker(BlockPos pos) {
        if (SpeedMineModule.INSTANCE != null && SpeedMineModule.INSTANCE.isEnabled()) {
            SpeedMineModule.INSTANCE.mine(pos);
        } else if (mc.gameMode != null) {
            mc.gameMode.startDestroyBlock(pos, Direction.UP);
        }
    }

    private BlockPos findNearbyShulker() {
        return findNearbyBlock(ShulkerBoxBlock.class, true);
    }

    private BlockPos findNearbyEnderChest() {
        return findNearbyBlock(EnderChestBlock.class, false);
    }

    private BlockPos findNearbyBlock(Class<?> blockType, boolean requireNoEntity) {
        BlockPos origin = mc.player.blockPosition();
        int limit = range.getValue().intValue();
        for (int x = -limit; x <= limit; x++) {
            for (int y = -limit; y <= limit; y++) {
                for (int z = -limit; z <= limit; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (!blockType.isInstance(mc.level.getBlockState(pos).getBlock())) continue;
                    if (blockType == ShulkerBoxBlock.class) {
                        if (!canOpenShulker(pos)) continue;
                    } else if (!mc.level.getBlockState(pos.above()).isAir()) {
                        continue;
                    }
                    if (requireNoEntity && !mc.level.getEntities(null, new AABB(pos)).isEmpty()) continue;
                    return pos;
                }
            }
        }
        return null;
    }

    private double getMinEnemyDistanceSq(BlockPos pos) {
        if (mc.level == null || mc.player == null) return 10000.0;

        double minDistance = 10000.0;
        Vec3 blockCenter = Vec3.atCenterOf(pos);

        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isSpectator()) continue;

            if (Booger.friendManager != null && Booger.friendManager.isFriend(player)) continue;

            double dist = player.distanceToSqr(blockCenter);
            if (dist < minDistance) {
                minDistance = dist;
            }
        }
        return minDistance;
    }

    private BlockPos findRandomPlacePos() {
        BlockPos origin = mc.player.blockPosition();
        int limit = range.getValue().intValue();
        BlockPos best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        double maxDistance = range.getValue() * range.getValue();

        for (int x = -limit; x <= limit; x++) {
            for (int y = -limit; y <= limit; y++) {
                for (int z = -limit; z <= limit; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (isSpeedMineReserved(pos)) continue;
                    if (!InteractionUtil.isPlaceable(pos, true)) continue;
                    if (mc.level.getBlockState(pos.below()).canBeReplaced()) continue;
                    if (!mc.level.getBlockState(pos.above()).isAir()) continue;
                    if (InteractionUtil.getPlaceSide(pos, range.getValue()) == null) continue;

                    double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < 1.0 || distance > maxDistance) continue;

                    int surround = 0;
                    for (Direction direction : Direction.Plane.HORIZONTAL) {
                        if (!mc.level.getBlockState(pos.relative(direction)).canBeReplaced()) surround++;
                    }

                    double score = surround * 0.5;

                    if (antiAntiRegear.getValue()) {
                        double enemyDistSq = getMinEnemyDistanceSq(pos);
                        if (enemyDistSq != 10000.0) {

                            score += enemyDistSq - (distance * 0.01);
                        } else {

                            score -= distance;
                        }
                    } else {

                        score -= distance;
                    }

                    if (score > bestScore) {
                        bestScore = score;
                        best = pos;
                    }
                }
            }
        }
        return best;
    }

    private PlacementTarget findShulkerPlaceTarget() {
        BlockPos origin = mc.player.blockPosition();
        int limit = range.getValue().intValue();
        PlacementTarget best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        double maxDistance = range.getValue() * range.getValue();

        for (int x = -limit; x <= limit; x++) {
            for (int y = -limit; y <= limit; y++) {
                for (int z = -limit; z <= limit; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (isSpeedMineReserved(pos)) continue;
                    if (!InteractionUtil.isPlaceable(pos, true)) continue;
                    if (mc.level.getBlockState(pos.below()).canBeReplaced()) continue;
                    Direction support = InteractionUtil.getPlaceSide(pos, range.getValue());
                    if (support == null || !isShulkerOpenSpace(pos.relative(support.getOpposite()))) continue;

                    double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < 1.0 || distance > maxDistance) continue;

                    int surround = 0;
                    for (Direction direction : Direction.Plane.HORIZONTAL) {
                        if (!mc.level.getBlockState(pos.relative(direction)).canBeReplaced()) surround++;
                    }

                    double score = surround * 0.5;

                    if (antiAntiRegear.getValue()) {
                        double enemyDistSq = getMinEnemyDistanceSq(pos);
                        if (enemyDistSq != 10000.0) {
                            score += enemyDistSq - (distance * 0.01);
                        } else {
                            score -= distance;
                        }
                    } else {
                        score -= distance;
                    }

                    if (score > bestScore) {
                        bestScore = score;
                        best = new PlacementTarget(pos.immutable(), support);
                    }
                }
            }
        }
        return best;
    }

    private boolean isSpeedMineReserved(BlockPos pos) {
        BlockPos breakPos = SpeedMineModule.getBreakPos();
        if (breakPos != null && pos.equals(breakPos)) return true;
        return pos.equals(SpeedMineModule.secondPos);
    }

    private boolean canOpenShulker(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ShulkerBoxBlock)) return false;
        return isShulkerOpenSpace(pos.relative(state.getValue(ShulkerBoxBlock.FACING)));
    }

    private boolean isShulkerOpenSpace(BlockPos pos) {
        return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
    }

    private boolean processArmorPhase(ShulkerBoxMenu menu) {
        for (int playerSlot = 36; playerSlot <= 39; playerSlot++) {
            Item desired = targetKit.get(playerSlot);
            if (desired == null || desired == Items.AIR) continue;
            if (mc.player.getInventory().getItem(playerSlot).is(desired)) continue;
            for (int shulkerSlot = 0; shulkerSlot < 27; shulkerSlot++) {
                if (menu.getSlot(shulkerSlot).getItem().is(desired)) {
                    windowClick(menu.containerId, shulkerSlot, 0, ClickType.QUICK_MOVE);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean doReturnExtras(ShulkerBoxMenu menu) {
        for (int playerSlot = 0; playerSlot < 36; playerSlot++) {
            int windowSlot = toShulkerPlayerSlot(playerSlot);
            ItemStack stack = menu.getSlot(windowSlot).getItem();
            if (stack.isEmpty()) continue;

            Item current = stack.getItem();
            Item desired = targetKit.getOrDefault(playerSlot, Items.AIR);
            if (itemsMatch(current, desired) || isItemNeededElsewhere(menu, current, playerSlot)) continue;
            if (isShulker(stack) || findEmptyShulkerSlot(menu) == -1) continue;

            windowClick(menu.containerId, windowSlot, 0, ClickType.QUICK_MOVE);
            return true;
        }
        return false;
    }

    private boolean doSortInventory(ShulkerBoxMenu menu) {
        for (int playerSlot = 0; playerSlot < 36; playerSlot++) {
            Item desired = targetKit.getOrDefault(playerSlot, Items.AIR);
            if (desired == null || desired == Items.AIR) continue;
            int destination = toShulkerPlayerSlot(playerSlot);
            if (itemsMatch(menu.getSlot(destination).getItem().getItem(), desired)) continue;

            int sourcePlayerSlot = findItemInMenu(menu, desired, playerSlot);
            if (sourcePlayerSlot == -1) continue;
            int source = toShulkerPlayerSlot(sourcePlayerSlot);
            windowClick(menu.containerId, destination, 0, ClickType.PICKUP);
            windowClick(menu.containerId, source, 0, ClickType.PICKUP);
            windowClick(menu.containerId, destination, 0, ClickType.PICKUP);
            return true;
        }
        return false;
    }

    private boolean doTakeNeeded(ShulkerBoxMenu menu) {
        for (Map.Entry<Integer, Item> entry : targetKit.entrySet()) {
            int playerSlot = entry.getKey();
            if (playerSlot < 0 || playerSlot >= 36) continue;
            Item desired = entry.getValue();
            if (desired == null || desired == Items.AIR) continue;
            int inventorySlot = toShulkerPlayerSlot(playerSlot);
            ItemStack current = menu.getSlot(inventorySlot).getItem();

            int source;
            if (!current.isEmpty()) {
                if (!itemsMatch(current.getItem(), desired) || current.getCount() >= current.getMaxStackSize()) continue;
                source = findStrictMatchInShulker(menu, current);
            } else {
                source = findBestItemInShulker(menu, desired);
            }
            if (source == -1) continue;

            windowClick(menu.containerId, source, 0, ClickType.PICKUP);
            windowClick(menu.containerId, inventorySlot, 0, ClickType.PICKUP);
            if (!menu.getCarried().isEmpty()) windowClick(menu.containerId, source, 0, ClickType.PICKUP);
            return true;
        }
        return false;
    }

    private int pickShulkerFromChest(ChestMenu menu) {
        int chestSlots = Math.min(27, menu.slots.size());
        if (!smartSearch.getValue()) {
            for (int slot = 0; slot < chestSlots; slot++) {
                if (isShulker(menu.getSlot(slot).getItem())) return slot;
            }
            return -1;
        }

        List<Item> missing = getMissingItems();
        int bestSlot = -1;
        int bestScore = -1;
        for (int slot = 0; slot < chestSlots; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!isShulker(stack)) continue;
            int score = scoreShulker(stack, missing);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        if (bestSlot != -1) return bestSlot;
        for (int slot = 0; slot < chestSlots; slot++) {
            if (isShulker(menu.getSlot(slot).getItem())) return slot;
        }
        return -1;
    }

    private List<Item> getMissingItems() {
        List<Item> result = new ArrayList<>();
        for (Map.Entry<Integer, Item> entry : targetKit.entrySet()) {
            int slot = entry.getKey();
            Item desired = entry.getValue();
            if (slot < 0 || slot >= 40 || desired == null || desired == Items.AIR) continue;
            ItemStack current = mc.player.getInventory().getItem(slot);
            boolean needs = !itemsMatch(current.getItem(), desired)
                    || (current.isStackable() && current.getCount() < current.getMaxStackSize());
            if (!needs) continue;
            boolean alreadyIncluded = false;
            for (Item item : result) {
                if (itemsMatch(item, desired)) {
                    alreadyIncluded = true;
                    break;
                }
            }
            if (!alreadyIncluded) result.add(desired);
        }
        return result;
    }

    private int scoreShulker(ItemStack shulker, List<Item> missing) {
        int score = 0;
        for (ItemStack stack : getShulkerContents(shulker)) {
            if (stack.isEmpty()) continue;
            for (Item item : missing) {
                if (itemsMatch(item, stack.getItem())) {
                    score += getItemCoin(stack.getItem());
                    break;
                }
            }
        }
        return score;
    }

    private List<ItemStack> getShulkerContents(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null) return List.of();
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack content : contents.nonEmptyItems()) result.add(content);
        return result;
    }

    private int getItemCoin(Item item) {
        if (isArmorItem(item)) return armorCoin.getValue();
        if (isWeaponItem(item)) return weaponCoin.getValue();
        return regearItemCoin.getValue();
    }

    private boolean isArmorItem(Item item) {
        return item == Items.NETHERITE_HELMET || item == Items.NETHERITE_CHESTPLATE
                || item == Items.NETHERITE_LEGGINGS || item == Items.NETHERITE_BOOTS
                || item == Items.DIAMOND_HELMET || item == Items.DIAMOND_CHESTPLATE
                || item == Items.DIAMOND_LEGGINGS || item == Items.DIAMOND_BOOTS
                || item == Items.ELYTRA || item == Items.TURTLE_HELMET;
    }

    private boolean isWeaponItem(Item item) {
        return item == Items.NETHERITE_SWORD || item == Items.DIAMOND_SWORD
                || item == Items.IRON_SWORD || item == Items.NETHERITE_PICKAXE
                || item == Items.DIAMOND_PICKAXE || item == Items.IRON_PICKAXE;
    }

    private boolean itemsMatch(Item first, Item second) {
        if (first == second) return true;
        boolean firstPiston = first == Items.PISTON || first == Items.STICKY_PISTON;
        boolean secondPiston = second == Items.PISTON || second == Items.STICKY_PISTON;
        return firstPiston && secondPiston;
    }

    private boolean isShulker(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private boolean isItemNeededElsewhere(ShulkerBoxMenu menu, Item item, int currentSlot) {
        for (Map.Entry<Integer, Item> entry : targetKit.entrySet()) {
            int targetSlot = entry.getKey();
            if (targetSlot >= 36 || targetSlot == currentSlot || !itemsMatch(entry.getValue(), item)) continue;
            if (!itemsMatch(menu.getSlot(toShulkerPlayerSlot(targetSlot)).getItem().getItem(), entry.getValue())) return true;
        }
        return false;
    }

    private int findItemInMenu(ShulkerBoxMenu menu, Item item, int ignoredSlot) {
        for (int slot = 0; slot < 36; slot++) {
            if (slot == ignoredSlot) continue;
            ItemStack stack = menu.getSlot(toShulkerPlayerSlot(slot)).getItem();
            if (itemsMatch(stack.getItem(), item) && !itemsMatch(targetKit.getOrDefault(slot, Items.AIR), item)) {
                return slot;
            }
        }
        return -1;
    }

    private int findBestItemInShulker(ShulkerBoxMenu menu, Item desired) {
        int best = -1;
        int count = -1;
        for (int slot = 0; slot < 27; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (itemsMatch(stack.getItem(), desired) && stack.getCount() > count) {
                count = stack.getCount();
                best = slot;
            }
        }
        return best;
    }

    private int findStrictMatchInShulker(ShulkerBoxMenu menu, ItemStack target) {
        for (int slot = 0; slot < 27; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (stack.getItem() == target.getItem() && ItemStack.isSameItemSameComponents(stack, target)) return slot;
        }
        return -1;
    }

    private int findEmptyShulkerSlot(ShulkerBoxMenu menu) {
        for (int slot = 0; slot < 27; slot++) {
            if (menu.getSlot(slot).getItem().isEmpty()) return slot;
        }
        return -1;
    }

    private int findShulkerInInventory() {
        for (int slot = 0; slot < 36; slot++) {
            if (isShulker(mc.player.getInventory().getItem(slot))) return slot;
        }
        return -1;
    }

    private int findItemInInventory(Item item) {
        for (int slot = 0; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(item)) return slot;
        }
        return -1;
    }

    private boolean hasEmptyInventorySlot() {
        for (int slot = 0; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).isEmpty()) return true;
        }
        return false;
    }

    private boolean isHeld(Predicate<ItemStack> matcher) {
        return matcher.test(mc.player.getInventory().getItem(mc.player.getInventory().getSelectedSlot()));
    }

    private void windowClick(int containerId, int slot, int button, ClickType type) {
        mc.gameMode.handleInventoryMouseClick(containerId, slot, button, type, mc.player);
    }

    private void closeContainer() {
        if (mc.player != null) mc.player.closeContainer();
    }

    private void touchAction() {
        long now = System.currentTimeMillis();
        lastActionTime = now;
        timeoutStart = now;
    }

    private long elapsed(long timestamp) {
        return System.currentTimeMillis() - timestamp;
    }

    private int toShulkerPlayerSlot(int playerSlot) {
        return playerSlot < 9 ? 54 + playerSlot : 27 + playerSlot - 9;
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        if (switchMode.getValue() != SwitchMode.DEFAULT) return switchMode.getValue().toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    private RotateMode resolveRotateMode() {
        if (rotateMode.getValue() != RotateMode.DEFAULT) return rotateMode.getValue();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        if (settings == null) return RotateMode.NONE;
        return switch (settings.rotateMode.getValue()) {
            case NONE -> RotateMode.NONE;
            case SMOOTH -> RotateMode.SMOOTH;
            case ONTICK -> RotateMode.ONTICK;
            case C06 -> RotateMode.C06;
        };
    }

    private boolean loadKit(String name) {
        targetKit.clear();
        Path path = getKitPath(name);
        if (path == null || !Files.isRegularFile(path)) return false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length < 3) continue;
                int slot = Integer.parseInt(parts[0].trim());
                if (slot == 40 || slot < 0 || slot > 39) continue;
                Identifier identifier = Identifier.parse(parts[1].trim() + ":" + parts[2].trim());
                Item item = BuiltInRegistries.ITEM.get(identifier).map(Holder.Reference::value).orElse(Items.AIR);
                if (item != Items.AIR) targetKit.put(slot, item);
            }
            return !targetKit.isEmpty();
        } catch (Exception ignored) {
            targetKit.clear();
            return false;
        }
    }

    private void swing(InteractionHand hand) {
        if (mc.player == null) return;
        switch (swingMode.getValue()) {
            case NONE -> {}
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> {
                if (mc.player.connection != null) {
                    mc.player.connection.send(new ServerboundSwingPacket(hand));
                }
            }
            case AUTO -> mc.player.swing(hand);
        }
    }

    private enum State {
        IDLE,
        PLACING_SHULKER,
        OPENING_SHULKER,
        INSIDE_SHULKER,
        PLACING_ECHEST,
        OPENING_ECHEST,
        INSIDE_ECHEST,
        DONE
    }

    private record PlacementTarget(BlockPos pos, Direction support) {
    }

    public enum RotateMode {
        DEFAULT, NONE, SMOOTH, ONTICK, C06;

        private AntiCheatModule.RotateMode toClientMode() {
            return switch (this) {
                case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
                case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
                case C06 -> AntiCheatModule.RotateMode.C06;
                case DEFAULT, NONE -> AntiCheatModule.RotateMode.NONE;
            };
        }
    }

    public enum SwitchMode {
        DEFAULT, NONE, NORMAL, SILENT, INVENTORY;

        private AntiCheatModule.SwitchMode toClientMode() {
            return switch (this) {
                case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
                case SILENT -> AntiCheatModule.SwitchMode.SILENT;
                case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
                case DEFAULT, NONE -> AntiCheatModule.SwitchMode.NONE;
            };
        }
    }

    public enum SwingMode {
        AUTO,
        MAIN,
        OFF,
        PACKET,
        NONE
    }
}
