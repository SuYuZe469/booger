package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import com.mojang.blaze3d.vertex.PoseStack;
import studio.booger.Booger;
import studio.booger.event.impl.entity.EntitySpawnedEvent;
import studio.booger.event.impl.entity.RemoveEntityEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.AutoCrystal.AutoCrystalDamage;
import studio.booger.features.modules.combat.AutoCrystal.CrystalPrediction;
import studio.booger.features.modules.player.SpeedMineModule;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.util.ServerboundInteractPacketFactory;
import studio.booger.util.InteractionUtil;
import studio.booger.util.models.Angles;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.BlockItem;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class AutoCrystalModule extends Module {
    public static final int ROTATION_PRIORITY = 600;
    public static AutoCrystalModule INSTANCE;
    public final Setting<Page> page = mode("Page", Page.MAIN);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.DEFAULT);
    public final Setting<Boolean> relaxedRotation = bool("RelaxedRotation", false);
    public final Setting<Boolean> feetLevelPriority = bool("FeetLevelPriority", true);
    public final Setting<Boolean> ignoreY = bool("IgnoreY", false);
    public final Setting<Double> ignoreYValue = num("IgnoreYY", 61.0, -64.0, 330.0, 1.0);
    public final Setting<Boolean> terrain = bool("Terrain", false);
    public final Setting<CalculationMode> calculation = mode("Calculation", CalculationMode.DAMAGE);
    public final Setting<EvaluationMode> evaluation = mode("Evaluation", EvaluationMode.DAMAGE);
    public final Setting<Double> minDamage = num("MinDamage", 6.0, 0.1, 36.0, 0.1);
    public final Setting<Double> maxSelfDamage = num("MaxSelfDamage", 12.0, 0.1, 36.0, 0.1);
    public final Setting<Float> balance = num("Balance", 2.0f, 0.1f, 10.0f, 0.1f);
    public final Setting<Float> factor = num("Factor", 2.0f, 0.1f, 10.0f, 0.1f);
    public final Setting<Boolean> suicide = bool("Suicide", false);

    public final Setting<Integer> placeAttempts = num("PlaceAttempts", 1, 1, 20);
    public final Setting<RangeType> placeType = mode("PlaceType", RangeType.STANDING);
    public final Setting<Double> placeRange = num("PlaceRange", 4.2, 0.0, 6.0, 0.01);
    public final Setting<Double> placeWallRange = num("PlaceWallRange", 4.2, 0.0, 6.0, 0.01);
    public final Setting<Long> placeDelay = num("PlaceDelay", 0L, 0L, 500L, 1L);
    public final Setting<Integer> placeMultipoint = num("PlaceMultipoint", 0, 0, 16);
    public final Setting<SwingMode> placeSwing = mode("PlaceSwing", SwingMode.AUTO);

    public final Setting<Integer> breakAttempts = num("BreakAttempts", 1, 1, 20);
    public final Setting<RangeType> breakType = mode("BreakType", RangeType.STANDING);
    public final Setting<Double> breakRange = num("BreakRange", 3.0, 0.0, 6.0, 0.01);
    public final Setting<Double> breakWallRange = num("BreakWallRange", 3.0, 0.0, 6.0, 0.01);
    public final Setting<Long> breakDelay = num("BreakDelay", 0L, 0L, 500L, 1L);
    public final Setting<Integer> breakMultipoint = num("BreakMultipoint", 0, 0, 16);
    public final Setting<SwingMode> breakSwing = mode("BreakSwing", SwingMode.AUTO);

    public final Setting<Boolean> setDead = bool("SetDead", false);
    public final Setting<Long> setDeadTime = num("SetDeadTime", 50L, 0L, 1000L, 1L);
    public final Setting<SetDeadMode> setDeadType = mode("SetDeadType", SetDeadMode.VISIBILITY);
    public final Setting<Long> attackDelay = num("Attack", 100L, 0L, 500L, 1L);
    public final Setting<Long> stuck = num("Stuck", 1500L, 0L, 5000L, 1L);
    public final Setting<Long> replace = num("Replace", 25L, -1L, 250L, 1L);
    public final Setting<Boolean> friendProtect = bool("FriendProtect", false);
    public final Setting<Float> friendProtectDamage = num("FriendProtectDamage", 10.0f, 0.1f, 36.0f, 0.1f);
    public final Setting<WeaknessMode> antiWeaknessMode = mode("AntiWeaknessMode", WeaknessMode.OFF);
    public final Setting<Integer> ticksExisted = num("Ticks", 0, 0, 10);
    public final Setting<Boolean> inhibit = bool("Inhibit", false);
    public final Setting<AddonMode> addons = mode("Addons", AddonMode.NONE);

    public final Setting<Boolean> outplace = bool("Outplace", false);
    public final Setting<Float> outplaceDamage = num("OutplaceDamage", 6.0f, 1.0f, 12.0f, 0.1f);
    public final Setting<Boolean> outplaceFriends = bool("OutplaceFriends", false);
    public final Setting<Boolean> items = bool("Items", false);
    public final Setting<Integer> itemsQuantity = num("ItemsQuantity", 8, 1, 64);
    public final Setting<Double> itemsRange = num("ItemsRange", 4.0, 0.1, 6.0, 0.01);
    public final Setting<Boolean> deflector = bool("Deflector", false);
    public final Setting<Float> deflectorDamage = num("DeflectorDamage", 8.0f, 0.1f, 16.0f, 0.1f);
    public final Setting<Float> deflectorReduction = num("DeflectorReduction", 2.0f, 1.0f, 10.0f, 0.1f);
    public final Setting<Boolean> multiTask = bool("MultiTask", false);
    public final Setting<Boolean> macePause = bool("MacePause", false, "Pauses AutoCrystal while MaceGod is enabled.");
    public final Setting<Boolean> pushPause = bool("PushPause", true, "Pauses AutoCrystal while HoleKick is pushing.");

    public final Setting<Double> pushPauseHealth = num("PushPauseHealth", -1.0, -1.0, 36.0, 0.5);
    public final Setting<Boolean> regearPause = bool("RegearPause", true, "Pauses AutoCrystal while AutoRegear is enabled.");

    public final Setting<Boolean> basePlace = bool("BasePlace", true);
    public final Setting<Double> basePlaceRange = num("BasePlaceRange", 5.0, 0.0, 6.0, 0.01);
    public final Setting<Long> baseDelay = num("BaseDelay", 500L, 0L, 5000L, 10L);
    public final Setting<Double> baseMin = num("BaseMin", 6.0, 0.0, 36.0, 0.1);
    public final Setting<Double> baseMax = num("BaseMax", 12.0, 0.0, 36.0, 0.1);
    public final Setting<Double> overrideMax = num("OverrideMax", 8.0, 0.0, 36.0, 0.1);
    public final Setting<Boolean> baseBalance = bool("BaseBalance", true);
    public final Setting<Boolean> onlyBelow = bool("OnlyBelow", true);
    public final Setting<Boolean> detectMining = bool("DetectMining", true);

    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.DEFAULT);
    public final Setting<ItemSpoof> itemSpoof = mode("ItemSpoof", ItemSpoof.OFF);
    public final Setting<Boolean> spoofOnlyWorking = bool("SpoofOnlyWorking", true);
    public final Setting<Boolean> simulate = bool("Simulate", false);
    public final Setting<Integer> simulateTicks = num("SimulateTicks", 0, 0, 100);
    public final Setting<Integer> steps = num("Steps", 0, 0, 100);
    public final Setting<Boolean> sound = bool("Sound", false);

    public final Setting<Boolean> faceplace = bool("Faceplace", true);
    public final Setting<Double> faceplaceHealth = num("FaceplaceHealth", 10.0, 0.0, 36.0, 0.1);
    public final Setting<Double> armor = num("Armor", 7.5, 0.0, 100.0, 0.1);
    public final Setting<Boolean> idle = bool("Idle", false);
    public final Setting<Boolean> collide = bool("Collide", false);

    public final Setting<Boolean> prediction = bool("Prediction", false);
    public final Setting<Integer> placeTicks = num("PredictionPlace", 2, 0, 7);
    public final Setting<Integer> breakTicks = num("PredictionBreak", 0, 0, 7);
    public final Setting<Boolean> self = bool("PredictionSelf", false);
    public final Setting<Boolean> extend = bool("Extend", false);
    public final Setting<Boolean> dynamic = bool("Dynamic", false);
    public final Setting<Long> max = num("Max", 500L, 50L, 3000L, 1L);
    public final Setting<Integer> packets = num("Packets", 1, 1, 40);
    public final Setting<Integer> offset = num("Offset", 0, 0, 20);

    public final Setting<Boolean> targetInvisibles = bool("Invisibles", true);
    public final Setting<Boolean> targetPlayers = bool("Players", true);
    public final Setting<Boolean> targetHostiles = bool("Hostiles", false);
    public final Setting<Boolean> targetAnimals = bool("Animals", false);
    public final Setting<Boolean> targetNeutral = bool("Neutral", false);

    public final Setting<Double> mineProgress = num("MineProgress", 90.0, 0.0, 100.0, 1.0);
    public final Setting<Boolean> ignoreDrops = bool("IgnoreDrops", true);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> boxColor = color("RenderBox", 255, 255, 255, 100);
    public final Setting<Color> lineColor = color("RenderLine", 255, 255, 255, 255);
    public final Setting<Float> width = num("RenderWidth", 1.0f, 0.0f, 2.0f, 0.01f);
    public final Setting<Boolean> fade = bool("Fade", false);
    public final Setting<Boolean> fadeAll = bool("FadeAll", false);
    public final Setting<Long> fadeTime = num("FadeTime", 250L, 0L, 1000L, 1L);
    public final Setting<Boolean> damage = bool("Damage", true);
    public final Setting<Color> damageColor = color("DamageColor", Color.WHITE);
    public final Setting<Boolean> font = bool("Font", false);
    public final Setting<Float> scale = num("Scale", 1.0f, 0.1f, 3.0f, 0.1f);

    private final Timer placeTimer = new Timer();
    private final Timer breakTimer = new Timer();
    private final Timer replaceTimer = new Timer();
    private final Timer baseTimer = new Timer();
    private final Timer calculationTimer = new Timer();
    private final Timer renderTimer = new Timer();
    private final DecimalFormat decimal = new DecimalFormat("0.0");
    private final Set<Integer> hiddenCrystals = new HashSet<>();
    private final Set<Integer> attackedCrystals = new HashSet<>();
    private final Map<Integer, Long> attackedAt = new HashMap<>();
    private final Map<Integer, Long> setDeadAt = new HashMap<>();
    private final Map<Integer, Long> entityAttackAt = new HashMap<>();
    private int highestEntityId;
    private final List<SimulatedCrystal> simulatedCrystals = new ArrayList<>();

    private static final List<BlockPos> EARTH_OFFSETS = createEarthOffsets();
    private boolean firstTick = true;
    private Candidate bestPosition;
    private Candidate bestFaceplace;
    private Candidate blockedPosition;
    private Candidate blockedFaceplace;
    private EndCrystal breakCrystal;
    private LivingEntity currentTarget;
    private float currentDamage;
    private float currentSelfDamage;
    private BlockPos basePosition;
    private boolean firstBase = true;
    private Vec3 renderPosition;
    private Vec3 renderPositionCurrent;
    private double renderAlpha;
    private boolean rotationPending;
    private boolean attackedThisTick;

    public AutoCrystalModule() {
        super("AutoCrystal", "Forever & EarthHack hybrid high-performance AutoCrystal.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    private void configureVisibility() {
        Setting<?>[] main = {rotateMode, relaxedRotation, feetLevelPriority, ignoreY, ignoreYValue, terrain, calculation, evaluation, minDamage,
                maxSelfDamage, balance, factor, suicide, placeAttempts, placeType, placeRange,
                placeWallRange, placeDelay, placeMultipoint, placeSwing, breakAttempts, breakType,
                breakRange, breakWallRange, breakDelay, breakMultipoint, breakSwing, setDead,
                setDeadTime, setDeadType, attackDelay, stuck, replace, friendProtect,
                friendProtectDamage, antiWeaknessMode, ticksExisted, inhibit,
                addons, outplace, outplaceDamage, outplaceFriends, items, itemsQuantity, itemsRange,
                deflector, deflectorDamage, deflectorReduction, multiTask, macePause, pushPause, pushPauseHealth, regearPause, switchMode,
                itemSpoof, spoofOnlyWorking, simulate, simulateTicks, steps, sound, faceplace,
                faceplaceHealth, armor, idle, collide, basePlace, basePlaceRange, baseDelay, baseMin, baseMax, overrideMax, baseBalance, onlyBelow, detectMining, prediction,
                placeTicks, breakTicks, self, extend, dynamic, max, packets, offset, targetInvisibles,
                targetPlayers, targetHostiles, targetAnimals, targetNeutral,
                mineProgress, ignoreDrops};
        for (Setting<?> setting : main) setting.setVisibility(v -> page.getValue() != Page.RENDER);

        rotateMode.setVisibility(v -> page.getValue() == Page.INTERACTION);
        relaxedRotation.setVisibility(v -> page.getValue() == Page.INTERACTION);
        feetLevelPriority.setVisibility(v -> page.getValue() == Page.INTERACTION);
        ignoreY.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        ignoreYValue.setVisibility(v -> page.getValue() == Page.CALCULATIONS && ignoreY.getValue());
        terrain.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        calculation.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        evaluation.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        minDamage.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        maxSelfDamage.setVisibility(v -> page.getValue() == Page.CALCULATIONS);
        balance.setVisibility(v -> page.getValue() == Page.CALCULATIONS && calculation.getValue() == CalculationMode.BALANCE);
        factor.setVisibility(v -> page.getValue() == Page.CALCULATIONS && calculation.getValue() == CalculationMode.BALANCE);
        suicide.setVisibility(v -> page.getValue() == Page.CALCULATIONS);

        for (Setting<?> setting : new Setting<?>[]{placeAttempts, placeType, placeRange, placeWallRange,
                placeDelay, placeMultipoint, placeSwing, breakAttempts, breakType, breakRange,
                breakWallRange, breakDelay, breakMultipoint, breakSwing}) {
            setting.setVisibility(v -> page.getValue() == Page.MAIN);
        }
        for (Setting<?> setting : new Setting<?>[]{setDead, setDeadTime, setDeadType, attackDelay,
                stuck, replace, friendProtect, friendProtectDamage, antiWeaknessMode,
                ticksExisted, inhibit, addons, outplace, outplaceDamage,
                outplaceFriends, items, itemsQuantity, itemsRange, deflector, deflectorDamage,
                deflectorReduction, multiTask, macePause, pushPause, pushPauseHealth, regearPause, switchMode, itemSpoof, spoofOnlyWorking, simulate, simulateTicks,
                steps, sound, targetInvisibles, targetPlayers, targetHostiles,
                targetAnimals, targetNeutral,
                mineProgress, ignoreDrops}) setting.setVisibility(v -> page.getValue() == Page.MAIN);
        itemSpoof.setVisibility(v -> page.getValue() == Page.MAIN);
        spoofOnlyWorking.setVisibility(v -> page.getValue() == Page.MAIN
                && itemSpoof.getValue() != ItemSpoof.OFF);

        for (Setting<?> setting : new Setting<?>[]{faceplace, faceplaceHealth, armor, idle, collide,
                basePlace, basePlaceRange, baseDelay, baseMin, baseMax, overrideMax, baseBalance, onlyBelow, detectMining}) setting.setVisibility(v -> page.getValue() == Page.BASE);
        for (Setting<?> setting : new Setting<?>[]{prediction, placeTicks, breakTicks, self, extend,
                dynamic, max, packets, offset}) setting.setVisibility(v -> page.getValue() == Page.PREDICTION);
        render.setVisibility(v -> page.getValue() == Page.RENDER);
        for (Setting<?> setting : new Setting<?>[]{boxColor, lineColor, width, fade, fadeAll,
                fadeTime, damage, damageColor, font, scale}) setting.setVisibility(v -> page.getValue() == Page.RENDER);

        basePlaceRange.setParent(basePlace);
        baseDelay.setParent(basePlace);
        baseMin.setParent(basePlace);
        baseMax.setParent(basePlace);
        overrideMax.setParent(basePlace);
        baseBalance.setParent(basePlace);
        onlyBelow.setParent(basePlace);
        detectMining.setParent(basePlace);

        pushPauseHealth.setParent(pushPause);

        placeWallRange.setParent(placeRange);
        breakWallRange.setParent(breakRange);
        ignoreYValue.setParent(ignoreY);
        factor.setParent(calculation);
        balance.setParent(calculation);
        setDeadTime.setParent(setDead);
        setDeadType.setParent(setDead);
        friendProtectDamage.setParent(friendProtect);
        outplaceDamage.setParent(outplace);
        outplaceFriends.setParent(outplace);
        itemsQuantity.setParent(items);
        itemsRange.setParent(items);
        deflectorDamage.setParent(deflector);
        deflectorReduction.setParent(deflector);
        simulateTicks.setParent(simulate);
        steps.setParent(simulate);
        sound.setParent(simulate);
        faceplaceHealth.setParent(faceplace);
        armor.setParent(faceplace);
        idle.setParent(faceplace);
        collide.setParent(faceplace);
        placeTicks.setParent(prediction);
        breakTicks.setParent(prediction);
        self.setParent(prediction);
        max.setParent(dynamic);
    }

    @Override
    public int getEventPriority(Class<?> eventType) {
        return eventType == TickEvent.Pre.class ? 600 : 0;
    }

    @Override
    public void onEnable() {
        resetState();
    }

    @Override
    public void onDisable() {
        resetState();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    public static ItemStack getSpoofItemStack() {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return null;
        ItemSpoof mode = INSTANCE.itemSpoof.getValue();
        if (mode == ItemSpoof.OFF) return null;

        if (mc.player != null && mc.player.isUsingItem()) return null;
        if (INSTANCE.spoofOnlyWorking.getValue() && !INSTANCE.hasSpoofTarget()) return null;

        return switch (mode) {
            case EMPTY -> ItemStack.EMPTY;
            case CRYSTAL -> new ItemStack(Items.END_CRYSTAL);
            case TOTEM -> new ItemStack(Items.TOTEM_OF_UNDYING);
            case OFF -> null;
        };
    }

    private boolean hasSpoofTarget() {
        return currentTarget != null
                && (bestPosition != null || bestFaceplace != null
                || blockedPosition != null || blockedFaceplace != null
                || basePosition != null || breakCrystal != null);
    }

    private void resetState() {
        bestPosition = null;
        firstTick = true;
        bestFaceplace = null;
        blockedPosition = null;
        blockedFaceplace = null;
        breakCrystal = null;
        currentTarget = null;
        currentDamage = 0.0f;
        currentSelfDamage = 0.0f;
        basePosition = null;
        firstBase = true;
        renderPosition = null;
        renderPositionCurrent = null;
        renderAlpha = 0.0;
        rotationPending = false;
        attackedThisTick = false;
        hiddenCrystals.clear();
        attackedCrystals.clear();
        attackedAt.clear();
        setDeadAt.clear();
        entityAttackAt.clear();
        highestEntityId = 0;
        simulatedCrystals.clear();
        placeTimer.reset();
        breakTimer.reset();
        replaceTimer.setMs(0L);
        baseTimer.reset();
        calculationTimer.reset();
        renderTimer.reset();
    }

    private void addSimulatedCrystal(BlockPos basePos) {
        if (basePos == null || !simulate.getValue() || simulateTicks.getValue() <= 0) return;
        simulatedCrystals.removeIf(crystal -> crystal.base().equals(basePos));
        simulatedCrystals.add(new SimulatedCrystal(basePos.immutable(), 0));
    }

    private void tickSimulatedCrystals() {
        if (!simulate.getValue()) {
            simulatedCrystals.clear();
            return;
        }
        for (int i = simulatedCrystals.size() - 1; i >= 0; i--) {
            SimulatedCrystal crystal = simulatedCrystals.get(i);
            if (sound.getValue() && mc.level != null) {
                Vec3 position = explosion(crystal.base());
                mc.level.playLocalSound(position.x, position.y, position.z,
                        mc.player != null && mc.player.tickCount % 15 == 0
                                ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK,
                        SoundSource.PLAYERS, 1.0f,
                        (mc.level.random.nextFloat() - mc.level.random.nextFloat()) * 0.2f + 1.0f,
                        false);
                mc.level.playLocalSound(position.x, position.y, position.z,
                        SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0f,
                        (1.0f + (mc.level.random.nextFloat() - mc.level.random.nextFloat()) * 0.2f) * 0.7f,
                        false);
            }
            if (crystal.age() + 1 >= simulateTicks.getValue()) {
                simulatedCrystals.remove(i);
            } else {
                simulatedCrystals.set(i, new SimulatedCrystal(crystal.base(), crystal.age() + 1));
            }
        }
    }

    @Override
    public String getDisplayInfo() {
        return currentTarget == null || currentDamage <= 0.0f ? null : decimal.format(currentDamage);
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        if (shouldPause()) {
            clearCombatState();
            return;
        }
        attackedThisTick = false;
        updateHighestEntityId();
        tickSimulatedCrystals();
        processSetDead();
        expireAttackedCrystals();
        attackedCrystals.removeIf(id -> mc.level.getEntity(id) == null);

        long interval = placeTimer.passedMs(100L) && breakTimer.passedMs(100L) ? 50L : 100L;
        if (firstTick || calculationTimer.passedMs(interval)) {
            calculationTimer.reset();
            calculate();
            firstTick = false;
        }
        interact();
    }

    @Subscribe
    public void onEntitySpawn(EntitySpawnedEvent event) {
        if (event.getEntity() != null) {
            entityAttackAt.putIfAbsent(event.getEntity().getId(), 0L);
            highestEntityId = Math.max(highestEntityId, event.getEntity().getId());
        }
        if (nullCheck() || shouldPause() || !(event.getEntity() instanceof EndCrystal crystal)) return;
        if (breakTimer.passedMs(breakDelay.getValue()) && crystalAgeAllowed(crystal)
                && canBreak(crystal) && worthBreaking(crystal)) {
            executeWithRotation(breakAim(crystal, null), () -> breakCrystal(crystal));
        }
    }

    @Subscribe
    public void onPacketSend(PacketEvent.Send event) {
        if (nullCheck()
                || !(event.getPacket() instanceof ServerboundInteractPacket packet)
                || packet.action.getType() != ServerboundInteractPacket.ActionType.ATTACK) return;
        int entityId = packet.entityId;
        Entity entity = mc.level.getEntity(entityId);
        if (!(entity instanceof EndCrystal)) return;
        if (ticksExisted.getValue() > 0 && entity.tickCount < ticksExisted.getValue()) {
            event.cancel();
            return;
        }
        if (!inhibit.getValue()) return;
        if (!attackedCrystals.add(entityId)) {
            attackedCrystals.remove(entityId);
            event.cancel();
        }
    }

    @Subscribe
    public void onEntityRemove(RemoveEntityEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) return;
        int id = entity.getId();
        attackedCrystals.remove(id);
        attackedAt.remove(id);
        setDeadAt.remove(id);
        hiddenCrystals.remove(id);
        entityAttackAt.remove(id);
    }

    private boolean worthBreaking(EndCrystal crystal) {
        return evaluateBreakCrystal(crystal, targets()).accepted();
    }

    private BreakDecision evaluateBreakCrystal(EndCrystal crystal, List<LivingEntity> targets) {
        return evaluateBreakCrystal(crystal, targets, 0.0f, false);
    }

    private BreakDecision evaluateBreakCrystal(EndCrystal crystal, List<LivingEntity> targets,
                                               float currentBest, boolean currentBestKills) {
        if (crystal == null || entityAgeMs(crystal) < attackDelay.getValue()) {
            return BreakDecision.REJECTED;
        }
        Prediction selfPrediction = predict(mc.player,
                prediction.getValue() && self.getValue() ? breakTicks.getValue() : 0);
        float selfDamage = damage(selfPrediction, crystal.position(), null);

        if (!suicide.getValue() && selfDamage >= health(mc.player)) {
            return BreakDecision.REJECTED;
        }

        float best = currentBest;
        LivingEntity bestTarget = null;
        boolean killing = currentBestKills;
        boolean accepted = false;
        for (LivingEntity target : targets) {
            if (isFriend(target)) continue;
            if (target.distanceToSqr(crystal.position()) > AutoCrystalDamage.RADIUS * AutoCrystalDamage.RADIUS) continue;
            float dealt = damage(predict(target, prediction.getValue() ? breakTicks.getValue() : 0),
                    crystal.position(), null);
            boolean kill = dealt >= health(target);

            if (dealt <= best || (!kill && dealt < 0.5f) || (killing && !kill)) continue;
            best = dealt;
            bestTarget = target;
            killing = kill;
            accepted = true;
        }
        Auxiliary auxiliary = bestAuxiliary(crystal.position(), targets);
        if (auxiliary != null && auxiliary.damage() > best) {
            best = auxiliary.damage();
            bestTarget = auxiliary.owner();
            killing = true;
            accepted = true;
        }
        return accepted ? new BreakDecision(true, bestTarget, best, selfDamage, killing) : BreakDecision.REJECTED;
    }

    private void calculate() {
        calculate(true);
    }

    private void calculate(boolean allowBreakSelection) {
        bestPosition = null;
        bestFaceplace = null;
        blockedPosition = null;
        blockedFaceplace = null;
        breakCrystal = null;
        currentTarget = null;
        currentDamage = 0.0f;
        currentSelfDamage = 0.0f;
        basePosition = null;

        List<LivingEntity> targets = targets();
        Prediction selfPrediction = predict(mc.player, prediction.getValue() && self.getValue() ? placeTicks.getValue() : 0);

        if (targets.isEmpty()) return;
        if (allowBreakSelection && !attackedThisTick) selectBreak(targets, selfPrediction);

        if (breakCrystal != null && !attackedThisTick) return;
        if (!placeTimer.passedMs(placeDelay.getValue())) return;

        List<Candidate> candidates = new ArrayList<>(EARTH_OFFSETS.size());
        BlockPos origin = BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        double maxY = targets.stream().mapToDouble(player -> player.getY() + 1.0).max().orElse(0.0);

        for (BlockPos offset : EARTH_OFFSETS) {
            BlockPos basePos = origin.offset(offset);
            if (offset.getY() + mc.player.getEyeY() > maxY) continue;

            Candidate candidate = evaluate(basePos, targets, selfPrediction, false);
            if (candidate != null) candidates.add(candidate);
        }

        double highestSelf = candidates.stream().mapToDouble(Candidate::selfDamage).max().orElse(0.0);
        double highestFriend = outplaceFriends.getValue() ? candidates.stream()
                .mapToDouble(candidate -> friendDamage(candidate.base())).max().orElse(0.0) : 0.0;
        boolean outplacing = outplace.getValue() && (highestSelf > outplaceDamage.getValue()
                || outplaceFriends.getValue() && highestFriend > friendProtectDamage.getValue());

        Candidate best = null;
        Candidate face = null;
        Candidate blocked = null;
        Candidate blockedFace = null;
        for (Candidate candidate : candidates) {
            if (candidate.blockedByCrystal() != null && !attackedThisTick) {
                if (candidate.killing() || candidate.damage() >= minDamage.getValue()) {
                    if (better(candidate, blocked)) blocked = candidate;
                } else if (faceplace.getValue() && better(candidate, blockedFace)) {
                    blockedFace = candidate;
                }
                continue;
            }
            if (candidate.killing() || candidate.damage() >= minDamage.getValue()) {
                if (better(candidate, best)) best = candidate;
            } else if (faceplace.getValue() && better(candidate, face)) {
                face = candidate;
            }
        }

        if (face != null && !shouldFaceplace(face, outplacing)) face = null;
        if (blockedFace != null && !shouldFaceplace(blockedFace, outplacing)) blockedFace = null;

        bestPosition = best;
        bestFaceplace = face;
        blockedPosition = blocked;
        blockedFaceplace = blockedFace;
        Candidate selected = best != null ? best : face;
        if (selected == null && blocked != null && !attackedThisTick) selected = blocked;
        if (selected == null && blockedFace != null && !attackedThisTick) selected = blockedFace;

        if (selected != null) {
            currentTarget = selected.target();
            currentDamage = selected.damage();
            currentSelfDamage = selected.selfDamage();
            renderPosition = renderOrigin(selected.base());
            renderTimer.reset();
        }

        if (basePlace.getValue() && hasObsidian() && (selected == null || currentDamage <= overrideMax.getValue())) {
            if (firstBase || baseTimer.passedMs(baseDelay.getValue())) {
                float bestBaseDamage = currentDamage;
                BlockPos bestBasePos = null;
                LivingEntity bestBaseTarget = null;
                float bestBaseSelfDamage = 0.0f;

                for (BlockPos pos : sphere(basePlaceRange.getValue())) {
                    BlockPos supportPos = pos.below();
                    if (!canPlaceBase(supportPos)) continue;
                    if (!canTouch(supportPos, basePlaceRange.getValue())) continue;
                    if (detectMining.getValue() && isMiningTarget(supportPos)) continue;

                    Vec3 aim = placementAim(supportPos);
                    if (aim == null || blockedByWall(aim, placeWallRange.getValue())) continue;

                    Vec3 explosionPos = explosion(supportPos);
                    float selfDmg = damage(selfPrediction, explosionPos, supportPos);
                    if (selfDmg > baseMax.getValue() || (!suicide.getValue() && selfDmg >= health(mc.player))) continue;

                    for (LivingEntity target : targets) {
                        if (isFriend(target)) continue;
                        if (onlyBelow.getValue() && pos.getY() - 0.5 > target.getY()) continue;
                        if (target.distanceToSqr(explosionPos) > AutoCrystalDamage.RADIUS * AutoCrystalDamage.RADIUS) continue;

                        Prediction predicted = predict(target, prediction.getValue() ? placeTicks.getValue() : 0);
                        float dealt = damage(predicted, explosionPos, supportPos);

                        if (dealt > bestBaseDamage
                                && dealt >= baseMin.getValue()
                                && (!baseBalance.getValue() || dealt >= selfDmg)
                                && (dealt >= health(target) || dealt >= baseMin.getValue())) {
                            bestBaseDamage = dealt;
                            bestBasePos = supportPos;
                            bestBaseTarget = target;
                            bestBaseSelfDamage = selfDmg;
                        }
                    }
                }

                if (bestBasePos != null && bestBaseDamage > currentDamage) {
                    basePosition = bestBasePos;
                    bestPosition = null;
                    bestFaceplace = null;
                    currentTarget = bestBaseTarget;
                    currentDamage = bestBaseDamage;
                    currentSelfDamage = bestBaseSelfDamage;
                    renderPosition = renderOrigin(bestBasePos);
                    renderTimer.reset();
                }
            }
        }
    }

    private Candidate evaluate(BlockPos basePos, List<LivingEntity> targets,
                               Prediction selfPrediction, boolean allowSupport) {
        EarthValidity validity = validatePosition(basePos, allowSupport);
        if (validity == null) return null;
        EndCrystal blockingCrystal = validity.blockedCrystal();
        Vec3 explosion = explosion(basePos);
        float selfDamage = damage(selfPrediction, explosion, validity.supportNeeded() ? basePos : null,
                validity.virtualBlocks());

        if (!suicide.getValue() && selfDamage >= health(mc.player)) return null;
        if (friendProtect.getValue() && friendDamage(basePos,
                validity.supportNeeded() ? validity.virtualBlocks() : Set.of()) > friendProtectDamage.getValue()) return null;

        LivingEntity target = null;
        float targetDamage = 0.0f;
        boolean killing = false;
        boolean reason = false;
        boolean collides = false;
        boolean enemyReaches = false;
        for (LivingEntity player : targets) {
            if (isFriend(player)) continue;
            if (player.distanceToSqr(explosion) > AutoCrystalDamage.RADIUS * AutoCrystalDamage.RADIUS) continue;
            Prediction predicted = predict(player, prediction.getValue() ? placeTicks.getValue() : 0);
            float dealt = damage(predicted, explosion, validity.supportNeeded() ? basePos : null,
                    validity.virtualBlocks());
            if (ignoreY.getValue() && player.getY() >= ignoreYValue.getValue()) continue;
            if (dealt > targetDamage) {
                targetDamage = dealt;
                target = player;
                killing = dealt >= health(player);

                if (player instanceof Player) {
                    reason = health(player) <= faceplaceHealth.getValue() || lowArmor(player);
                    collides = collide.getValue() && collidesNext((Player) player, basePos);
                    enemyReaches = player.getEyePosition().distanceTo(Vec3.atCenterOf(basePos)) < placeRange.getValue();
                } else {
                    reason = false;
                    collides = false;
                    enemyReaches = false;
                }
            }
        }
        Auxiliary auxiliary = bestAuxiliary(explosion(basePos), targets);
        if (auxiliary != null && auxiliary.damage() > targetDamage) {
            targetDamage = auxiliary.damage();
            target = auxiliary.owner();
            killing = true;
            reason = false;
        }
        if (target == null || targetDamage < 1.0f) return null;
        if (!passesCalculation(targetDamage, selfDamage)) return null;
        boolean faceplaceSpam = collide.getValue() && (collides
                || crystalBox(basePos).intersects(target.getBoundingBox()));
        return new Candidate(basePos.immutable(), target, targetDamage, selfDamage, killing, reason,
                collides, faceplaceSpam, enemyReaches, blockingCrystal, validity.supportNeeded());
    }

    private boolean shouldFaceplace(Candidate candidate, boolean outplacing) {
        boolean outplaceReason = outplacing && candidate.enemyReaches();
        boolean collisionReason = candidate.faceplaceSpam();
        if (!placeTimer.passedMs(500L) && !collisionReason && !outplaceReason) return false;
        if (candidate.faceplaceReason()) return true;
        if (!outplaceReason) {
            return candidate.damage() > 1.0f && (idle.getValue() || collisionReason);
        }
        return candidate.selfDamage() <= 1.0f;
    }

    private void selectBreak(List<LivingEntity> targets, Prediction selfPrediction) {
        if (!breakTimer.passedMs(breakDelay.getValue())) return;
        EndCrystal selectedCrystal = null;
        BreakDecision selected = BreakDecision.REJECTED;

        AABB area = mc.player.getBoundingBox().inflate(6.0);
        float bestDamage = 0.0f;
        boolean bestKills = false;
        for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, area, Entity::isAlive)) {
            if (!canBreak(crystal)) continue;
            if (!crystalAgeAllowed(crystal)) continue;
            BreakDecision decision = evaluateBreakCrystal(crystal, targets, bestDamage, bestKills);

            if (decision.accepted()) {
                selectedCrystal = crystal;
                selected = decision;
                bestDamage = decision.damage();
                bestKills = decision.killing();
            }
        }
        breakCrystal = selectedCrystal;
        if (selectedCrystal != null) {
            currentTarget = selected.target();
            currentDamage = selected.damage();
            currentSelfDamage = selected.selfDamage();
        }
    }

    private boolean crystalAgeAllowed(EndCrystal crystal) {
        return crystal != null && (ticksExisted.getValue() <= 0 || crystal.tickCount >= ticksExisted.getValue());
    }

    private boolean better(Candidate candidate, Candidate current) {
        if (current == null) return true;
        if (!candidate.supportNeeded() && current.supportNeeded()) return true;
        if (candidate.supportNeeded() && !current.supportNeeded()) return false;
        if (candidate.supportNeeded() == current.supportNeeded()
                && (candidate.blockedByCrystal() == null) != (current.blockedByCrystal() == null)) {
            return candidate.blockedByCrystal() == null;
        }

        if (feetLevelPriority.getValue()) {
            boolean candidateAtFeet = sameFeetLevel(candidate);
            boolean currentAtFeet = sameFeetLevel(current);
            if (candidateAtFeet != currentAtFeet) return candidateAtFeet;
        }
        if (evaluation.getValue() == EvaluationMode.RATIO) {
            return ratio(candidate.damage(), candidate.selfDamage()) > ratio(current.damage(), current.selfDamage());
        }
        return candidate.damage() > current.damage();
    }

    private boolean sameFeetLevel(Candidate candidate) {
        return candidate != null && candidate.target() != null
                && candidate.base() != null
                && candidate.base().getY() + 1 == (int) Math.floor(candidate.target().getY());
    }

    private boolean passesCalculation(float dealt, float selfDamage) {
        if (calculation.getValue() == CalculationMode.BALANCE) return ratio(dealt, selfDamage) > factor.getValue();
        return selfDamage <= maxSelfDamage.getValue();
    }

    private float ratio(float dealt, float selfDamage) {
        float safeSelf = Math.max(selfDamage, 0.1f);
        float b = balance.getValue();
        return dealt * b / (safeSelf * (1.0f / b));
    }

    private void interact() {
        if (rotationPending) return;

        if (basePosition != null && (firstBase || baseTimer.passedMs(baseDelay.getValue()))) {
            BlockPos base = basePosition.immutable();
            Direction side = InteractionUtil.getPlaceSide(base, basePlaceRange.getValue());
            Vec3 aim = side == null ? null : InteractionUtil.getPlaceHitVec(base, side);
            if (aim != null) {
                executeWithRotation(aim, () -> placeBase(base));
                return;
            }
        }

        if (breakCrystal != null && breakCrystal.isAlive() && breakTimer.passedMs(breakDelay.getValue())) {
            EndCrystal crystal = breakCrystal;
            executeWithRotation(breakAim(crystal, null), () -> {
                breakCrystal(crystal);
                if (!attackedThisTick) return;
                if (!replacePassed()) return;
                calculate(false);
                interactPlacement();
            });
            return;
        }

        interactPlacement();
    }

    private void interactPlacement() {
        if (!placeTimer.passedMs(placeDelay.getValue()) || !replacePassed()) return;
        Candidate selected = bestPosition != null ? bestPosition : bestFaceplace;
        if (selected == null) return;
        BlockPos basePos = selected.base().immutable();
        Vec3 aim = placementAim(basePos);
        if (aim != null) executeWithRotation(aim, () -> placeCrystal(basePos));
    }

    private void executeWithRotation(Vec3 aim, Runnable action) {
        if (action == null) return;
        AntiCheatModule.RotateMode mode = resolveRotateMode();
        if (aim == null || mode == AntiCheatModule.RotateMode.NONE
                || Booger.rotationManager == null) {
            action.run();
            return;
        }
        if (mode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(aim), ROTATION_PRIORITY, action);
            return;
        }
        Booger.rotationManager.silent(Angles.pos(aim), action, mode);
    }

    private void placeCrystal(BlockPos basePos) {
        if (!isCrystalBase(mc.level.getBlockState(basePos)) || !isAirLike(basePos.above())
                || (oldVersion() && !isAirLike(basePos.above(2)))) return;
        EndCrystal existing = findBlockingCrystal(basePos);
        if (existing != null && existing.isAlive() && !isRecentlyAttacked(existing)) return;
        BlockHitResult hit = new BlockHitResult(
                new Vec3(basePos.getX() + 0.5, basePos.getY(), basePos.getZ() + 0.5),
                Direction.DOWN, basePos, false);
        withItem(Items.END_CRYSTAL, hand -> {
            for (int i = 0; i < placeAttempts.getValue(); i++) {
                InteractionResult result = mc.gameMode.useItemOn(mc.player, hand, hit);
                swing(hand, placeSwing.getValue(), result);
            }
            if (simulate.getValue()) addSimulatedCrystal(basePos);
            runExtendPrediction();
            placeTimer.reset();
            renderPosition = renderOrigin(basePos);
            renderTimer.reset();
        });
    }

    private void placeBase(BlockPos pos) {
        if (!canPlaceBase(pos)) return;
        if (detectMining.getValue() && isMiningTarget(pos)) return;
        Direction side = InteractionUtil.getPlaceSide(pos, basePlaceRange.getValue());
        if (side == null || Booger.switchManager == null) return;

        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                stack -> stack.is(Items.OBSIDIAN) || stack.is(Items.CRYING_OBSIDIAN),
                resolveSwitchMode(), this);
        if (!lease.isUsable()) return;

        try {
            if (InteractionUtil.place(pos, false, InteractionHand.MAIN_HAND, true, side)) {
                firstBase = false;
                baseTimer.reset();
                basePosition = null;
            }
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private boolean canPlaceBase(BlockPos pos) {
        if (pos == null || !mc.level.getBlockState(pos).canBeReplaced()) return false;
        if (InteractionUtil.getPlaceSide(pos, basePlaceRange.getValue()) == null) return false;
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, new AABB(pos), Entity::isAlive)) {
            if (!(entity instanceof ItemEntity)) return false;
        }
        return true;
    }

    private boolean isMiningTarget(BlockPos pos) {
        return SpeedMineModule.INSTANCE != null && SpeedMineModule.INSTANCE.isEnabled() && pos.equals(SpeedMineModule.getBreakPos());
    }

    private boolean hasObsidian() {
        if (mc.player.getOffhandItem().is(Items.OBSIDIAN) || mc.player.getMainHandItem().is(Items.OBSIDIAN)) return true;
        int limit = resolveSwitchMode() == AntiCheatModule.SwitchMode.INVENTORY ? 36 : 9;
        for (int slot = 0; slot < limit; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.OBSIDIAN)) return true;
        }
        return false;
    }

    private List<BlockPos> sphere(double range) {
        Vec3 eye = mc.player.getEyePosition();
        int radius = (int) Math.ceil(range);
        BlockPos center = BlockPos.containing(eye);
        List<BlockPos> positions = new ArrayList<>();
        double rangeSqr = range * range;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (Vec3.atCenterOf(pos).distanceToSqr(eye) <= rangeSqr) positions.add(pos);
                }
            }
        }
        return positions;
    }

    private void breakCrystal(EndCrystal crystal) {
        if (crystal == null || !crystal.isAlive() || !canBreak(crystal)) return;
        boolean[] performed = {false};
        Runnable attack = () -> {
            InteractionHand crystalHand = mc.player.getOffhandItem().is(Items.END_CRYSTAL)
                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            for (int i = 0; i < breakAttempts.getValue(); i++) {
                mc.gameMode.attack(mc.player, crystal);
                swing(crystalHand, breakSwing.getValue(), null);
                performed[0] = true;
            }
        };
        if (mc.player.hasEffect(MobEffects.WEAKNESS) && antiWeaknessMode.getValue() != WeaknessMode.OFF) {
            withItems(stack -> stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES),
                    weaknessSwitchMode(), hand -> attack.run());
        } else {
            attack.run();
        }
        if (!performed[0]) return;
        breakTimer.reset();
        attackedThisTick = true;
        long attackTime = System.nanoTime() / 1_000_000L;
        attackedAt.put(crystal.getId(), attackTime);
        entityAttackAt.put(crystal.getId(), attackTime);
        replaceTimer.reset();
        if (setDead.getValue()) {
            setDeadAt.put(crystal.getId(), System.currentTimeMillis() + Math.max(0L, setDeadTime.getValue()));
        }
        breakCrystal = null;
    }

    private void runExtendPrediction() {
        if (!extend.getValue() || mc.player == null || mc.level == null || !isSafeForExtend()) return;
        if (dynamic.getValue()) {
            if (currentTarget == null || !(currentTarget instanceof Player player)) return;
            long pop = Booger.popManager == null ? 0L : Booger.popManager.getLastPopMillis(player);
            long elapsed = pop == 0L ? Long.MAX_VALUE : System.nanoTime() / 1_000_000L - pop;
            if (elapsed <= 50L || elapsed > 50L + max.getValue()) return;
        }
        InteractionHand crystalHand = mc.player.getOffhandItem().is(Items.END_CRYSTAL)
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        for (int i = 0; i < packets.getValue(); i++) {
            int entityId = highestEntityId + offset.getValue() + i;
            Entity entity = mc.level.getEntity(entityId);
            if (entity != null && !(entity instanceof EndCrystal)) continue;
            mc.player.connection.send(ServerboundInteractPacketFactory.createAttack(
                    entityId, mc.player.isShiftKeyDown()));
            swing(crystalHand, breakSwing.getValue(), null);
        }
    }

    private boolean isSafeForExtend() {
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive()) continue;
            if (isDangerous(player)) return false;
        }
        return true;
    }

    private boolean isDangerous(Player player) {
        ItemStack main = player.getMainHandItem();
        return main.is(Items.BOW) || main.is(Items.EXPERIENCE_BOTTLE)
                || main.is(ItemTags.PICKAXES) || main.is(ItemTags.SHOVELS);
    }

    private void updateHighestEntityId() {
        if (mc.level == null) return;
        for (Entity entity : mc.level.entitiesForRendering()) {
            highestEntityId = Math.max(highestEntityId, entity.getId());
        }
    }

    private void withItem(Item item, java.util.function.Consumer<InteractionHand> action) {
        withItems(stack -> stack.is(item), action);
    }

    private void withItems(Predicate<ItemStack> matcher, java.util.function.Consumer<InteractionHand> action) {
        withItems(matcher, resolveSwitchMode(), action);
    }

    private void withItems(Predicate<ItemStack> matcher, AntiCheatModule.SwitchMode switchMode,
                           java.util.function.Consumer<InteractionHand> action) {
        if (mc.player == null || matcher == null || action == null) return;
        if (matcher.test(mc.player.getMainHandItem())) {
            action.accept(InteractionHand.MAIN_HAND);
            return;
        }
        if (matcher.test(mc.player.getOffhandItem())) {
            action.accept(InteractionHand.OFF_HAND);
            return;
        }
        if (Booger.switchManager == null) return;
        SwitchManager.Lease lease = Booger.switchManager.switchToOwned(matcher, switchMode, this);
        if (!lease.isUsable()) return;
        try {
            action.accept(InteractionHand.MAIN_HAND);
        } finally {
            Booger.switchManager.revert(lease);
        }
    }

    private AntiCheatModule.SwitchMode weaknessSwitchMode() {
        if (antiWeaknessMode.getValue() == WeaknessMode.NORMAL) {
            AntiCheatModule.SwitchMode configured = resolveSwitchMode();
            return configured == AntiCheatModule.SwitchMode.NONE
                    ? AntiCheatModule.SwitchMode.NORMAL : configured;
        }
        AntiCheatModule.SwitchMode configured = resolveSwitchMode();
        return configured == AntiCheatModule.SwitchMode.NONE
                ? AntiCheatModule.SwitchMode.SILENT : configured;
    }

    private void swing(InteractionHand hand, SwingMode mode, InteractionResult result) {
        switch (mode) {
            case NONE -> {}
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> mc.player.connection.send(new ServerboundSwingPacket(hand));
            case AUTO -> mc.player.swing(hand);
        }
    }

    private float damage(Prediction prediction, Vec3 explosion, BlockPos assumedBase) {
        return damage(prediction, explosion, assumedBase,
                assumedBase == null ? Set.of() : Set.of(assumedBase));
    }

    private float damage(Prediction prediction, Vec3 explosion, BlockPos assumedBase,
                         Set<BlockPos> virtualBlocks) {
        if (prediction == null || prediction.entity() == null) return 0.0f;
        if (ignoreY.getValue() && prediction.entity().getY() >= ignoreYValue.getValue()) return 0.0f;
        return AutoCrystalDamage.calculate(mc.level, prediction.entity(), prediction.box(), explosion,
                assumedBase, false, true, minedPositions(), terrain.getValue(),
                virtualBlocks == null ? Set.of() : virtualBlocks);
    }

    private Prediction predict(LivingEntity player, int ticks) {
        if (player == null || !prediction.getValue() || ticks <= 0) return new Prediction(player, player.getBoundingBox());
        if (!(player instanceof Player predictedPlayer)) return new Prediction(player, player.getBoundingBox());
        int clamped = ticks >= 7 ? 7 : Math.max(0, ticks);
        AABB box = CrystalPrediction.predict(mc.level, predictedPlayer, clamped,
                new CrystalPrediction.Settings(true, 1.0, 1.0, 1.0));
        return new Prediction(player, box);
    }

    private Set<BlockPos> minedPositions() {
        if (addons.getValue() != AddonMode.MINING || SpeedMineModule.INSTANCE == null
                || !SpeedMineModule.INSTANCE.isEnabled()
                || SpeedMineModule.progress < mineProgress.getValue() / 100.0) return Set.of();
        Set<BlockPos> positions = new HashSet<>();
        BlockPos breakPos = SpeedMineModule.INSTANCE.getCurrentPos();
        BlockPos doublePos = SpeedMineModule.INSTANCE.getDoublePos();
        if (breakPos != null) positions.add(breakPos.immutable());
        if (doublePos != null) positions.add(doublePos.immutable());
        return positions;
    }

    private Auxiliary bestAuxiliary(Vec3 explosion, List<LivingEntity> targets) {
        Auxiliary best = null;
        List<LivingEntity> targetPool = targets == null || targets.isEmpty() ? targets() : targets;
        if (items.getValue()) {
            for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(explosion, explosion).inflate(itemsRange.getValue() + 1.0), Entity::isAlive)) {
                ItemStack stack = item.getItem();
                if (stack.isEmpty() || (!isExcludedItem(stack)
                        && stack.getCount() < itemsQuantity.getValue())) continue;
                LivingEntity owner = firstTarget(item.position(), targetPool, itemsRange.getValue());
                if (owner == null) continue;
                float dealt = auxiliaryDamage(item, explosion);
                if (dealt > 5.0f && (best == null || dealt > best.damage())) best = new Auxiliary(owner, dealt);
            }
        }
        if (deflector.getValue()) {
            for (Entity entity : mc.level.getEntitiesOfClass(Entity.class,
                    new AABB(explosion, explosion).inflate(AutoCrystalDamage.RADIUS), Entity::isAlive)) {
                if (!(entity instanceof ThrownEnderpearl) && !(entity instanceof AbstractArrow)) continue;
                if (entity instanceof AbstractArrow arrow && arrow.isInGround()) continue;
                if (!(entity instanceof OwnableEntity ownable) || !(ownable.getOwner() instanceof LivingEntity owner)
                        || owner == mc.player || isFriend(owner) || !targetPool.contains(owner)) continue;
                float dealt = auxiliaryDamage(entity, explosion) / Math.max(1.0f, deflectorReduction.getValue());
                if (dealt >= deflectorDamage.getValue() && (best == null || dealt > best.damage())) {
                    best = new Auxiliary(owner, dealt);
                }
            }
        }
        return best;
    }

    private boolean isExcludedItem(ItemStack stack) {
        return stack.is(Items.TOTEM_OF_UNDYING) || stack.getMaxStackSize() == 1
                || stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private LivingEntity firstTarget(Vec3 position, List<LivingEntity> targets, double range) {
        double maxDistance = range * range;
        for (LivingEntity player : targets) {
            if (isFriend(player)) continue;
            if (player.getEyePosition().distanceToSqr(position) <= maxDistance) return player;
        }
        return null;
    }

    private float auxiliaryDamage(Entity entity, Vec3 explosion) {
        if (entity == null || explosion == null) return 0.0f;
        return AutoCrystalDamage.calculateEntity(mc.level, entity, explosion, minedPositions(), terrain.getValue());
    }

    private float friendDamage(BlockPos basePos) {
        return friendDamage(basePos, Set.of());
    }

    private float friendDamage(BlockPos basePos, Set<BlockPos> virtualBlocks) {
        if (Booger.friendManager == null) return 0.0f;
        float total = 0.0f;
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || !isFriend(player)) continue;
            Prediction predicted = predict(player, prediction.getValue() ? placeTicks.getValue() : 0);
            total += damage(predicted, explosion(basePos), virtualBlocks.isEmpty() ? null : basePos,
                    virtualBlocks);
        }
        return total;
    }

    private boolean lowArmor(LivingEntity player) {
        if (armor.getValue() <= 0.0) return false;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || stack.getMaxDamage() <= 0) continue;
            double durability = (stack.getMaxDamage() - stack.getDamageValue()) * 100.0 / stack.getMaxDamage();
            if (durability < armor.getValue()) return true;
        }
        return false;
    }

    private boolean collidesNext(Player player, BlockPos basePos) {
        if (!AntiCheatModule.predictionEnabled() || player == null || basePos == null) return false;
        AABB baseBox = new AABB(basePos);
        Vec3 current = player.position();
        for (int ticks = 1; ticks <= 2; ticks++) {
            AABB predicted = CrystalPrediction.predict(mc.level, player, ticks,
                    new CrystalPrediction.Settings(true, 1.0, 1.0, 1.0));
            if (predicted == null) continue;
            Vec3 predictedPosition = new Vec3((predicted.minX + predicted.maxX) * 0.5,
                    predicted.minY, (predicted.minZ + predicted.maxZ) * 0.5);
            if (current.distanceToSqr(predictedPosition) <= 3.4899284E-4) continue;
            if (predicted.inflate(0.03409882741414, 0.0, 0.03409882741414).intersects(baseBox)) {
                return true;
            }
        }
        return false;
    }

    private static AABB crystalBox(BlockPos basePos) {
        return new AABB(basePos.getX(), basePos.getY() + 1.0, basePos.getZ(),
                basePos.getX() + 1.0, basePos.getY() + 3.0, basePos.getZ() + 1.0);
    }

    private boolean canTouch(BlockPos basePos, double range) {
        if (basePos == null || mc.level == null || mc.player == null) return false;
        Direction side = InteractionUtil.getPlaceSide(basePos, range);
        return side != null && mc.player.getEyePosition().distanceTo(InteractionUtil.getPlaceHitVec(basePos, side)) <= range;
    }

    private Vec3 placementAim(BlockPos basePos) {
        if (basePos == null) return null;
        return new Vec3(basePos.getX() + 0.5, basePos.getY(), basePos.getZ() + 0.5);
    }

    private boolean blockedByWall(Vec3 point, double allowedRange) {
        return point != null && !visible(point) && mc.player.getEyePosition().distanceTo(point) > allowedRange;
    }

    private EndCrystal findBlockingCrystal(BlockPos basePos) {
        if (basePos == null || mc.level == null) return null;
        return mc.level.getEntitiesOfClass(EndCrystal.class, crystalBox(basePos), Entity::isAlive).stream()
                .filter(crystal -> entityAgeMs(crystal) >= stuck.getValue())
                .min(Comparator.comparingDouble(crystal -> {
                    float selfDamage = damage(predict(mc.player, prediction.getValue() && self.getValue()
                            ? breakTicks.getValue() : 0), crystal.position(), null);
                    return selfDamage + mc.player.getEyePosition().distanceToSqr(attackPoint(crystal)) * 0.001;
                }))
                .orElse(null);
    }

    private EarthValidity validatePosition(BlockPos basePos, boolean allowSupport) {
        if (basePos == null || mc.level == null || mc.player == null
                || !mc.level.getWorldBorder().isWithinBounds(basePos)) return null;

        BlockState state = mc.level.getBlockState(basePos);
        if (!isCrystalBase(state)) return null;

        Vec3 baseCenter = Vec3.atCenterOf(basePos);
        double placeDistance = visiblePlacementBlock(basePos) ? placeRange.getValue() : placeWallRange.getValue();
        if (!withinRange(placeType.getValue(), baseCenter, placeDistance)) return null;

        BlockPos crystalPos = basePos.above();
        if (!isAirLike(crystalPos) || (oldVersion() && !isAirLike(crystalPos.above()))) return null;

        AABB rangeBox = new AABB(basePos.getX() + 0.5, basePos.getY() + 1.5, basePos.getZ() + 0.5,
                basePos.getX() + 0.5, basePos.getY() + 1.5, basePos.getZ() + 0.5).inflate(1.0);
        double breakDistance = visible(rangeBox, AntiCheatModule.splitter())
                ? breakRange.getValue() : breakWallRange.getValue();
        if (!withinRange(breakType.getValue(), rangeBox, breakDistance)) return null;

        List<EndCrystal> crystals = new ArrayList<>(4);
        AABB occupancy = crystalBox(basePos);
        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, occupancy, Entity::isAlive)) {
            if (!entity.getBoundingBox().intersects(occupancy)) continue;
            if (entity instanceof EndCrystal crystal) {
                if (entityAgeMs(crystal) < stuck.getValue() || crystals.size() >= 4) continue;
                crystals.add(crystal);
                continue;
            }
            if (entity instanceof ItemEntity item && ignoredDrop(item)) continue;
            return null;
        }
        EndCrystal blocked = crystals.stream()
                .min(Comparator.comparingDouble(crystal -> damage(
                        predict(mc.player, prediction.getValue() && self.getValue() ? breakTicks.getValue() : 0),
                        crystal.position(), null)))
                .orElse(null);
        return new EarthValidity(false, blocked, Set.of());
    }

    private boolean ignoredDrop(ItemEntity item) {
        ItemStack stack = item.getItem();
        boolean obsidianDrop = stack.is(Items.OBSIDIAN);
        return ignoreDrops.getValue() && obsidianDrop
                || !AntiCheatModule.accurate() && entityAgeMs(item) < stuck.getValue();
    }

    private boolean visible(Vec3 point) {
        if (point == null || mc.level == null || mc.player == null) return false;
        HitResult result = mc.level.clip(new ClipContext(mc.player.getEyePosition(), point,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return result.getType() == HitResult.Type.MISS;
    }

    private boolean visible(AABB box, boolean split) {
        if (box == null || mc.level == null || mc.player == null) return false;
        Vec3 eye = mc.player.getEyePosition();
        if (!split) {
            HitResult result = mc.level.clip(new ClipContext(eye, box.getCenter(),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            return result.getType() != HitResult.Type.BLOCK;
        }
        Vec3[] points = {
                new Vec3(box.minX, box.minY, box.minZ),
                new Vec3(box.maxX, box.minY, box.minZ),
                new Vec3(box.minX, box.minY, box.maxZ),
                new Vec3(box.maxX, box.minY, box.maxZ),
                new Vec3(box.minX, box.maxY, box.minZ),
                new Vec3(box.maxX, box.maxY, box.minZ),
                new Vec3(box.minX, box.maxY, box.maxZ),
                new Vec3(box.maxX, box.maxY, box.maxZ),
                box.getCenter()
        };
        for (Vec3 point : points) {
            HitResult result = mc.level.clip(new ClipContext(eye, point,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            if (result.getType() != HitResult.Type.BLOCK) return true;
        }
        return false;
    }

    private boolean visiblePlacementBlock(BlockPos pos) {
        if (pos == null || mc.level == null || mc.player == null) return false;
        HitResult result = mc.level.clip(new ClipContext(mc.player.getEyePosition(),
                Vec3.atCenterOf(pos), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return result instanceof BlockHitResult hit && hit.getBlockPos().equals(pos);
    }

    private boolean withinRange(RangeType type, Vec3 point, double range) {
        if (point == null || range < 0.0) return false;
        for (RangeType origin : RangeType.values()) {
            if (!origin.isOrigin() || !type.includes(origin)) continue;
            if (rangeOrigin(origin).distanceToSqr(point) <= range * range) return true;
        }
        return false;
    }

    private boolean withinRange(RangeType type, AABB box, double range) {
        if (box == null || range < 0.0) return false;
        for (RangeType originType : RangeType.values()) {
            if (!originType.isOrigin() || !type.includes(originType)) continue;
            Vec3 origin = rangeOrigin(originType);
            double dx = Math.max(box.minX - origin.x, Math.max(0.0, origin.x - box.maxX));
            double dy = Math.max(box.minY - origin.y, Math.max(0.0, origin.y - box.maxY));
            double dz = Math.max(box.minZ - origin.z, Math.max(0.0, origin.z - box.maxZ));
            if (dx * dx + dy * dy + dz * dz <= range * range) return true;
        }
        return false;
    }

    private boolean canBreak(EndCrystal crystal) {
        if (crystal == null || !crystal.isAlive()) return false;
        if (!mc.level.getWorldBorder().isWithinBounds(crystal.blockPosition())) return false;
        AABB box = crystal.getBoundingBox();
        Vec3 aim = attackPoint(crystal);
        if (aim == null) return false;
        double range = visibleCrystal(crystal)
                ? breakRange.getValue() : breakWallRange.getValue();
        return withinRange(breakType.getValue(), box, range);
    }

    private boolean visibleCrystal(EndCrystal crystal) {
        if (crystal == null || mc.player == null || mc.level == null) return false;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 center = crystal.getBoundingBox().getCenter();

        HitResult block = mc.level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, mc.player));
        return block.getType() == HitResult.Type.MISS;
    }

    private Vec3 rangeOrigin(RangeType type) {
        if (type == RangeType.BASE) return mc.player.position();
        if (type == RangeType.SNEAKING) return mc.player.position().add(0.0,
                mc.player.getEyeHeight(Pose.CROUCHING), 0.0);
        return mc.player.getEyePosition();
    }

    private boolean isRecentlyAttacked(EndCrystal crystal) {
        Long time = attackedAt.get(crystal.getId());
        return time != null && stuck.getValue() > 0L
                && System.nanoTime() / 1_000_000L - time < stuck.getValue();
    }

    private boolean replacePassed() {
        long delay = replace.getValue();
        return delay < 0L || replaceTimer.passedMs(delay);
    }

    private long entityAgeMs(Entity entity) {
        if (entity == null) return Long.MAX_VALUE;
        long attackTime = entityAttackAt.getOrDefault(entity.getId(), 0L);
        return Math.max(0L, System.nanoTime() / 1_000_000L - attackTime);
    }

    private Vec3 attackPoint(EndCrystal crystal) {
        AABB box = crystal.getBoundingBox();
        Vec3 point = multipointPoint(box, breakMultipoint.getValue());
        if (point != null) return point;

        return new Vec3(crystal.getX(), crystal.getY()
                + crystal.getEyeHeight(crystal.getPose()) * 0.5, crystal.getZ());
    }

    private Vec3 breakAim(EndCrystal crystal, BlockPos knownBase) {
        if (crystal == null) return null;
        if (!relaxedRotation.getValue()) return attackPoint(crystal);
        BlockPos base = knownBase == null ? crystal.blockPosition().below() : knownBase;
        return placementAim(base);
    }

    private Vec3 multipointPoint(AABB box, int points) {
        if (box == null || points <= 0 || mc.player == null || mc.level == null) return null;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 best = null;
        double bestDistance = Double.MAX_VALUE;
        int samples = Math.max(1, Math.min(16, points));
        for (int x = 0; x <= samples; x++) {
            for (int y = 0; y <= samples; y++) {
                for (int z = 0; z <= samples; z++) {
                    Vec3 point = new Vec3(
                            box.minX + (box.maxX - box.minX) * x / samples,
                            box.minY + (box.maxY - box.minY) * y / samples,
                            box.minZ + (box.maxZ - box.minZ) * z / samples);
                    double distance = eye.distanceToSqr(point);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = point;
                    }
                }
            }
        }
        return best;
    }

    private boolean isCrystalBase(BlockState state) {
        return state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK);
    }

    private boolean isReplaceable(BlockPos pos) {
        return mc.level.getBlockState(pos).canBeReplaced();
    }

    private boolean isAirLike(BlockPos pos) {
        return mc.level.getBlockState(pos).isAir() || minedPositions().contains(pos);
    }

    private boolean hasBase(BlockPos pos) {
        return isCrystalBase(mc.level.getBlockState(pos));
    }

    private boolean oldVersion() {
        return AntiCheatModule.oldVersion();
    }

    private List<LivingEntity> targets() {
        List<LivingEntity> result = new ArrayList<>();
        double rangeSqr = 18.0 * 18.0;
        for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class,
                mc.player.getBoundingBox().inflate(18.0), Entity::isAlive)) {
            if (!isValidTarget(entity, null) || mc.player.distanceToSqr(entity) > rangeSqr) continue;
            result.add(entity);
        }
        return result;
    }

    private boolean isValidTarget(LivingEntity entity, Vec3 explosion) {
        if (entity == null || entity == mc.player || !entity.isAlive()) return false;
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (!targetInvisibles.getValue() && entity.isInvisible()) return false;
        boolean selected;
        if (entity instanceof Player player) {
            selected = targetPlayers.getValue();
        } else if (entity instanceof Monster) {
            selected = targetHostiles.getValue();
        } else if (entity instanceof Animal || entity instanceof AmbientCreature
                || entity.getType() == EntityType.SQUID || entity.getType() == EntityType.GLOW_SQUID) {
            selected = targetAnimals.getValue();
        } else if (entity instanceof NeutralMob) {
            selected = targetNeutral.getValue() && !((NeutralMob) entity).isAngry();
        } else {
            selected = false;
        }
        if (!selected) return false;
        return explosion == null || entity.distanceToSqr(explosion)
                <= AutoCrystalDamage.RADIUS * AutoCrystalDamage.RADIUS;
    }

    private boolean isFriend(LivingEntity entity) {
        return entity instanceof Player player && Booger.friendManager != null
                && Booger.friendManager.isFriend(player);
    }

    private boolean shouldPause() {
        if (!multiTask.getValue() && mc.player.isUsingItem()) return true;

        if (macePause.getValue() && MaceGodModule.INSTANCE != null && MaceGodModule.INSTANCE.isEnabled()) return true;

        if (pushPause.getValue() && HoleKickModule.INSTANCE != null && HoleKickModule.INSTANCE.isActive()) {
            double threshold = pushPauseHealth.getValue();
            if (threshold <= -1.0) {
                return true;
            }

            LivingEntity target = currentTarget;
            if (target == null) {
                List<LivingEntity> list = targets();
                if (!list.isEmpty()) target = list.get(0);
            }

            if (target != null && health(target) < threshold) {

            } else {
                return true;
            }
        }

        if (regearPause.getValue() && AutoRegearModule.INSTANCE != null && AutoRegearModule.INSTANCE.isEnabled()) return true;
        return mc.screen instanceof AbstractContainerScreen<?>;
    }

    private void clearCombatState() {
        bestPosition = null;
        bestFaceplace = null;
        blockedPosition = null;
        blockedFaceplace = null;
        breakCrystal = null;
        basePosition = null;
        currentTarget = null;
        currentDamage = 0.0f;
        currentSelfDamage = 0.0f;
        rotationPending = false;
        attackedThisTick = false;
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    private void expireAttackedCrystals() {
        long now = System.nanoTime() / 1_000_000L;
        long timeout = Math.max(0L, stuck.getValue());
        attackedAt.entrySet().removeIf(entry -> {
            int id = entry.getKey();
            Entity entity = mc.level.getEntity(id);
            boolean expired = timeout == 0L || now - entry.getValue() >= timeout;
            if (entity == null || expired) {
                attackedCrystals.remove(id);
                if (entity == null) hiddenCrystals.remove(id);
                return true;
            }
            return false;
        });
    }

    private void processSetDead() {
        if (setDeadAt.isEmpty()) return;
        long now = System.currentTimeMillis();

        List<Integer> expired = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : setDeadAt.entrySet()) {
            if (now >= entry.getValue()) expired.add(entry.getKey());
        }
        for (int id : expired) {
            setDeadAt.remove(id);
            Entity entity = mc.level.getEntity(id);
            if (entity != null) {
                if (setDeadType.getValue() == SetDeadMode.KILL || setDeadType.getValue() == SetDeadMode.FULL) {
                    mc.level.removeEntity(id, Entity.RemovalReason.KILLED);
                }
                if (setDeadType.getValue() == SetDeadMode.VISIBILITY || setDeadType.getValue() == SetDeadMode.FULL) {
                    hiddenCrystals.add(id);
                }
            }
        }
    }

    private float health(LivingEntity player) {
        return player.getHealth() + player.getAbsorptionAmount();
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        RotateMode configured = rotateMode.getValue();
        if (configured != RotateMode.DEFAULT) return configured.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.RotateMode.NONE : settings.rotateMode.getValue();
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode configured = switchMode.getValue();
        if (configured != SwitchMode.DEFAULT) return configured.toClientMode();
        AntiCheatModule settings = AntiCheatModule.getInstance();
        return settings == null ? AntiCheatModule.SwitchMode.NONE : settings.switchMode.getValue();
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (nullCheck()) return;
        if (renderPosition == null) return;
        boolean visible = !renderTimer.passedMs(fadeTime.getValue());
        renderAlpha = fade.getValue() ? interpolate(renderAlpha, visible ? 1.0 : 0.0, 0.2) : (visible ? 1.0 : 0.0);
        if (renderAlpha <= 0.001) {
            renderPositionCurrent = null;
            return;
        }
        renderPositionCurrent = renderPositionCurrent == null
                ? renderPosition
                : new Vec3(interpolate(renderPositionCurrent.x, renderPosition.x, 0.35),
                interpolate(renderPositionCurrent.y, renderPosition.y, 0.35),
                interpolate(renderPositionCurrent.z, renderPosition.z, 0.35));
        if (!render.getValue()) return;
        AABB box = new AABB(renderPositionCurrent.x - 0.5, renderPositionCurrent.y,
                renderPositionCurrent.z - 0.5, renderPositionCurrent.x + 0.5,
                renderPositionCurrent.y + 1.0, renderPositionCurrent.z + 0.5);
        Color fill = withAlpha(boxColor.getValue(), renderAlpha);
        Color line = withAlpha(lineColor.getValue(), renderAlpha);
        if (fill.getAlpha() > 0) RenderUtil.drawBoxFilled(event.getMatrix(), box, fill);
        if (line.getAlpha() > 0) RenderUtil.drawBox(event.getMatrix(), box, line, width.getValue());
        if (damage.getValue() && currentDamage > 0.0f) drawDamageText(renderPositionCurrent, decimal.format(currentDamage));
    }

    private void drawDamageText(Vec3 position, String text) {
        RenderUtil.drawText3D(position.add(0.0, 1.2, 0.0), text,
                scale.getValue().floatValue(), 7.0f, damageColor.getValue().getRGB(), true);
    }

    public BlockPos getPlacePos() {
        Candidate selected = bestPosition != null ? bestPosition : bestFaceplace;
        return selected == null ? null : selected.base();
    }

    public float getCurrentDamage() {
        return currentDamage;
    }

    public static AutoCrystalModule getInstance() {
        return INSTANCE;
    }

    public Setting<Float> maxFriendDamage() {
        return friendProtectDamage;
    }

    public void attack(EndCrystal crystal) {
        if (crystal == null || nullCheck() || !isEnabled() || !canBreak(crystal)) return;
        executeWithRotation(breakAim(crystal, null), () -> breakCrystal(crystal));
    }

    public void resetBreakTimer() {
        breakTimer.reset();
    }

    public static boolean isHiddenCrystal(int entityId) {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.hiddenCrystals.contains(entityId);
    }

    public static BlockPos getRenderPos() {
        if (INSTANCE == null || !INSTANCE.isEnabled() || INSTANCE.renderPosition == null) return null;
        return BlockPos.containing(INSTANCE.renderPosition);
    }

    private static List<BlockPos> createEarthOffsets() {
        List<BlockPos> offsets = new ArrayList<>();
        for (int x = -7; x <= 7; x++) {
            for (int y = -7; y <= 7; y++) {
                for (int z = -7; z <= 7; z++) {
                    if (x * x + y * y + z * z < 49) offsets.add(new BlockPos(x, y, z));
                }
            }
        }
        return List.copyOf(offsets);
    }

    private static Vec3 explosion(BlockPos base) {
        return new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
    }

    private static Vec3 renderOrigin(BlockPos base) {
        return new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
    }

    private static double interpolate(double from, double to, double factor) {
        return from + (to - from) * Math.max(0.0, Math.min(1.0, factor));
    }

    private static Color withAlpha(Color color, double multiplier) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, (int) Math.round(color.getAlpha() * multiplier))));
    }

    private record Candidate(BlockPos base, LivingEntity target, float damage, float selfDamage,
                             boolean killing, boolean faceplaceReason, boolean collides,
                             boolean faceplaceSpam, boolean enemyReaches, EndCrystal blockedByCrystal,
                             boolean supportNeeded) {
    }

    private record EarthValidity(boolean supportNeeded, EndCrystal blockedCrystal,
                                 Set<BlockPos> virtualBlocks) {
    }

    private record Prediction(LivingEntity entity, AABB box) {
    }

    private record Auxiliary(LivingEntity owner, float damage) {
    }

    private record SimulatedCrystal(BlockPos base, int age) {
    }

    private record BreakDecision(boolean accepted, LivingEntity target, float damage,
                                 float selfDamage, boolean killing) {
        private static final BreakDecision REJECTED = new BreakDecision(false, null, 0.0f, 0.0f, false);
    }

    public enum Page { MAIN, INTERACTION, CALCULATIONS, BASE, PREDICTION, RENDER }
    public enum RangeType {
        STANDING(1), BASE(2), SNEAKING(4),
        STANDING_BASE(3), STANDING_SNEAKING(5), BASE_SNEAKING(6), ALL(7);

        private final int mask;

        RangeType(int mask) {
            this.mask = mask;
        }

        private boolean isOrigin() {
            return this == STANDING || this == BASE || this == SNEAKING;
        }

        private boolean includes(RangeType origin) {
            return (mask & origin.mask) != 0;
        }
    }
    public enum CalculationMode { DAMAGE, BALANCE }
    public enum EvaluationMode { DAMAGE, RATIO }
    public enum ItemSpoof { OFF, EMPTY, CRYSTAL, TOTEM }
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
    public enum WeaknessMode { OFF, NORMAL, SILENT }
    public enum AddonMode { NONE, MINING }
    public enum SetDeadMode { KILL, VISIBILITY, FULL }
    public enum SwingMode { AUTO, MAIN, OFF, PACKET, NONE }
}
