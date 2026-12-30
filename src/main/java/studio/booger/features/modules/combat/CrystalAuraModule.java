package studio.booger.features.modules.combat;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.RunGameLoopEvent;
import studio.booger.event.impl.entity.EntitySpawnedEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.AntiCheatModule;
import studio.booger.features.modules.combat.AutoCrystal.AutoCrystalDamage;
import studio.booger.features.modules.combat.AutoCrystal.CrystalPrediction;
import studio.booger.features.modules.combat.AutoCrystal.prediction.RemotePredictionTracker;
import studio.booger.features.modules.combat.CrystalAura.CrystalCalcManager;
import studio.booger.features.modules.combat.CrystalAura.CrystalOptimizer;
import studio.booger.features.settings.Setting;
import studio.booger.manager.SwitchManager;
import studio.booger.manager.EventManager;
import studio.booger.util.InteractionUtil;
import studio.booger.util.ServerboundInteractPacketFactory;
import studio.booger.util.chat.ChatUtil;
import studio.booger.util.chat.SimpleSignature;
import studio.booger.util.models.Angles;
import studio.booger.util.models.PerSecond;
import studio.booger.util.models.QueueAverage;
import studio.booger.util.models.Timer;
import studio.booger.util.render.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class CrystalAuraModule extends Module {

    public static CrystalAuraModule INSTANCE;

    public enum Page { MAIN, ROTATION, BREAK, PLACE, FACEPLACE, PAUSE, RENDER }
    public enum RotateMode { DEFAULT, NONE, SMOOTH, ONTICK, C06 }
    public enum SwitchMode { DEFAULT, NONE, NORMAL, SILENT, INVENTORY }
    public enum SwingMode { AUTO, MAIN, OFF, PACKET, NONE }
    public enum SetDeadMode { KILL, VISIBILITY, BOTH }
    public enum ItemSpoof { OFF, EMPTY, CRYSTAL, TOTEM }
    public enum CalcMode { TICK, FRAME }
    public enum PosMode { SINGLE, DOUBLE, SMART }
    public enum SequentialMode { STRICT, STRONG }
    public enum ExplodeMode { NORMAL, PACKET }

    public final Setting<Page> page = mode("Page", Page.PAUSE);

    public final Setting<Double> targetRange = num("TargetRange", 15.0, 1.0, 15.0, 0.5);
    public final Setting<Boolean> prediction = bool("Prediction", true);
    public final Setting<Integer> placeTicks = num("PredictionPlace", 3, 0, 7);
    public final Setting<Integer> breakTicks = num("PredictionBreak", 2, 0, 7);
    public final Setting<Boolean> self = bool("PredictionSelf", true);
    public final Setting<Boolean> multitaskConfig = bool("Multitask", false);
    public final Setting<Double> minDamage = num("MinDamage", 4.0, 1.0, 36.0, 0.5);
    public final Setting<Double> maxSelfDamage = num("MaxSelfDamage", 36.0, 2.0, 36.0, 0.5);

    public final Setting<RotateMode> rotateMode = mode("RotateMode", RotateMode.NONE);
    public final Setting<Boolean> relaxedRotation = bool("RelaxedRotation", false);

    public final Setting<ExplodeMode> explodeMode = mode("ExplodeMode", ExplodeMode.PACKET);
    public final Setting<Double> breakRange = num("BreakRange", 6.0, 1.0, 6.0, 0.1);
    public final Setting<Long> breakDelay = num("BreakDelay", 0L, 0L, 1000L, 5L);
    public final Setting<Integer> attackAttempts = num("AttackPackets", 1, 1, 3);
    public final Setting<Boolean> setDead = bool("SetDead", true);
    public final Setting<Long> setDeadTime = num("SetDeadDelay", 0L, 0L, 500L, 5L);
    public final Setting<SetDeadMode> setDeadType = mode("SetDeadType", SetDeadMode.BOTH);
    public final Setting<Boolean> tpsSync = bool("TpsSync", false);

    public final Setting<SequentialMode> sequentialMode = mode("Sequential", SequentialMode.STRICT);
    public final Setting<PosMode> posMode = mode("PosMode", PosMode.SINGLE);
    public final Setting<Integer> smartMinCps = num("SmartMinCPS", 15, 1, 40);
    public final Setting<Integer> smartMaxCps = num("SmartMaxCPS", 25, 5, 60);
    public final Setting<Long> smartDelay = num("SmartDelay", 50L, 0L, 2000L, 10L);

    public final Setting<Double> placeRange = num("PlaceRange", 6.0, 1.0, 6.0, 0.1);
    public final Setting<Integer> placeLimit = num("PlaceLimit", 10, 1, 10);
    public final Setting<Boolean> protocolPlace = bool("Protocol", false);

    public final Setting<Boolean> idPredict = bool("IDPredict", true);
    public final Setting<Integer> predictPackets = num("PredictPackets", 3, 1, 10);
    public final Setting<Integer> predictOffset = num("PredictOffset", 0, 0, 10);

    public final Setting<Boolean> breakBlockingCrystal = bool("BreakBlockingCrystal", true);
    public final Setting<Boolean> itemBlocking = bool("ItemBlocking", true);
    public final Setting<CalcMode> calcMode = mode("CalcMode", CalcMode.FRAME);

    public final Setting<Boolean> facePlace = bool("FacePlace", true);
    public final Setting<Double> minFaceDamage = num("MinFaceDamage", 0.5, 0.5, 10.0, 0.1);
    public final Setting<Double> faceHealth = num("Health", 6.0, 1.0, 36.0, 0.5);
    public final Setting<Long> normalFaceDelay = num("NormalFaceDelay", 150L, 0L, 1000L, 10L);
    public final Setting<Long> lowHealthDelay = num("LowHealthDelay", 50L, 0L, 1000L, 10L);
    public final Setting<Boolean> faceDebug = bool("FaceDebug", false);

    public final Setting<ItemSpoof> itemSpoof = mode("ItemSpoof", ItemSpoof.TOTEM);
    public final Setting<Boolean> spoofOnlyWorking = bool("SpoofOnlyWorking", false);
    public final Setting<SwitchMode> switchMode = mode("SwitchMode", SwitchMode.INVENTORY);
    public final Setting<SwingMode> swingMode = mode("SwingMode", SwingMode.PACKET);
    public final Setting<Boolean> antiWeakness = bool("AntiWeakness", false);
    public final Setting<Boolean> macePause = bool("MacePause", true);
    public final Setting<Boolean> pushPause = bool("PushPause", true);
    public final Setting<Double> pushPauseHealth = num("PushPauseHealth", -1.0, -1.0, 36.0, 0.5);
    public final Setting<Boolean> regearPause = bool("RegearPause", true);

    public final Setting<Boolean> render = bool("Render", true);
    public final Setting<Color> fill = color("Fill", 98, 207, 216, 21);
    public final Setting<Color> box = color("Box", 105, 216, 216, 255);
    public final Setting<Long> fadeTime = num("FadeTime", 500L, 0L, 2000L, 50L);
    public final Setting<Boolean> text = bool("DamageText", true);
    public final Setting<Color> textColor = color("TextColor", 255, 255, 255, 255);
    public final Setting<Double> textScale = num("TextScale", 1.0, 0.1, 5.0, 0.1);

    private final ExecutorService calculationExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "CrystalAura-Calc-Thread");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean isCalculating = new AtomicBoolean(false);

    public final CrystalOptimizer optimizer = new CrystalOptimizer();
    public final CrystalCalcManager crystalCalc = new CrystalCalcManager(this);

    private final Timer attackTimer = new Timer();
    private final Timer facePlaceTimer = new Timer();
    private volatile boolean isCurrentActionFacePlace = false;
    private volatile boolean isTargetLowHealth = false;

    private volatile EndCrystal currentAttack;
    private volatile BlockPos currentPlace;
    private volatile double currentPlaceDamage;
    private volatile BlockPos currentPlace2;
    private volatile double currentPlaceDamage2;

    private int crystalsPlacedThisTick = 0;

    private boolean smartUseDouble = false;
    private final Timer cpsLowTimer = new Timer();
    private final Timer cpsHighTimer = new Timer();

    private final Map<Integer, Long> attackPackets = new ConcurrentHashMap<>();
    private final Map<Integer, Long> setDeadAt = new ConcurrentHashMap<>();
    private final Set<Integer> hiddenCrystals = ConcurrentHashMap.newKeySet();
    private final Map<BlockPos, FadeAnimation> fadeAnimations = new ConcurrentHashMap<>();
    private final QueueAverage breakTimeStat = new QueueAverage(20);
    private final PerSecond cpsStat = new PerSecond();
    private static final DecimalFormat DECIMAL = new DecimalFormat("0.00");

    private int highestId = 0;
    private final Set<Integer> deadCrystals = ConcurrentHashMap.newKeySet();
    private long lastFrameCalcTime = 0L;
    private static final long FRAME_CALC_MIN_INTERVAL_MS = 10L;

    private long lastFaceDebugLog = 0L;
    private static final long FACE_DEBUG_INTERVAL_MS = 500L;
    private static final int FACE_DEBUG_SIG = 0x5CADEB;
    private int dbgScanned, dbgNoBase, dbgEntBlocked, dbgSelfSkip, dbgTrackA, dbgTrackB, dbgWeak, dbgZero;
    private int dbgBreakCands, dbgBreakSelfSkip, dbgAttacked;
    private double dbgMaxDmg, dbgMaxNormalDmg, dbgMaxFaceDmg, dbgBestBreakDmg;
    private BlockPos dbgBestPos;
    private Vec3 dbgBestExplosion;
    private BlockPos dbgFirstPos;
    private Vec3 dbgFirstExplosion;
    private int dbgPlaceCalls, dbgPlaceBlocked, dbgPlaceNoSide, dbgPlaceSwitchFail, dbgPlaceSent;

    public CrystalAuraModule() {
        super("CrystalAura", "Adaptive Crystal Aura with Burst ID Prediction.", Category.COMBAT);
        INSTANCE = this;
        configureVisibility();
    }

    private void configureVisibility() {
        targetRange.setVisibility(v -> page.getValue() == Page.MAIN);
        prediction.setVisibility(v -> page.getValue() == Page.MAIN);
        placeTicks.setVisibility(v -> page.getValue() == Page.MAIN && prediction.getValue());
        breakTicks.setVisibility(v -> page.getValue() == Page.MAIN && prediction.getValue());
        self.setVisibility(v -> page.getValue() == Page.MAIN && prediction.getValue());
        multitaskConfig.setVisibility(v -> page.getValue() == Page.MAIN);
        minDamage.setVisibility(v -> page.getValue() == Page.MAIN);
        maxSelfDamage.setVisibility(v -> page.getValue() == Page.MAIN);

        rotateMode.setVisibility(v -> page.getValue() == Page.ROTATION);
        relaxedRotation.setVisibility(v -> page.getValue() == Page.ROTATION && rotateMode.getValue() != RotateMode.NONE);

        explodeMode.setVisibility(v -> page.getValue() == Page.BREAK);
        breakRange.setVisibility(v -> page.getValue() == Page.BREAK);
        breakDelay.setVisibility(v -> page.getValue() == Page.BREAK);
        attackAttempts.setVisibility(v -> page.getValue() == Page.BREAK);
        setDead.setVisibility(v -> page.getValue() == Page.BREAK);
        setDeadTime.setVisibility(v -> page.getValue() == Page.BREAK && setDead.getValue());
        setDeadType.setVisibility(v -> page.getValue() == Page.BREAK && setDead.getValue());
        tpsSync.setVisibility(v -> page.getValue() == Page.BREAK);

        sequentialMode.setVisibility(v -> page.getValue() == Page.PLACE);
        posMode.setVisibility(v -> page.getValue() == Page.PLACE);
        smartMinCps.setVisibility(v -> page.getValue() == Page.PLACE && posMode.getValue() == PosMode.SMART);
        smartMaxCps.setVisibility(v -> page.getValue() == Page.PLACE && posMode.getValue() == PosMode.SMART);
        smartDelay.setVisibility(v -> page.getValue() == Page.PLACE && posMode.getValue() == PosMode.SMART);

        placeRange.setVisibility(v -> page.getValue() == Page.PLACE);
        placeLimit.setVisibility(v -> page.getValue() == Page.PLACE);
        protocolPlace.setVisibility(v -> page.getValue() == Page.PLACE);

        idPredict.setVisibility(v -> page.getValue() == Page.PLACE);
        predictPackets.setVisibility(v -> page.getValue() == Page.PLACE && idPredict.getValue());
        predictOffset.setVisibility(v -> page.getValue() == Page.PLACE && idPredict.getValue());

        breakBlockingCrystal.setVisibility(v -> page.getValue() == Page.PLACE);
        itemBlocking.setVisibility(v -> page.getValue() == Page.PLACE);
        calcMode.setVisibility(v -> page.getValue() == Page.PLACE);

        facePlace.setVisibility(v -> page.getValue() == Page.FACEPLACE);
        minFaceDamage.setVisibility(v -> page.getValue() == Page.FACEPLACE && facePlace.getValue());
        faceHealth.setVisibility(v -> page.getValue() == Page.FACEPLACE && facePlace.getValue());
        normalFaceDelay.setVisibility(v -> page.getValue() == Page.FACEPLACE && facePlace.getValue());
        lowHealthDelay.setVisibility(v -> page.getValue() == Page.FACEPLACE && facePlace.getValue());
        faceDebug.setVisibility(v -> page.getValue() == Page.FACEPLACE);

        itemSpoof.setVisibility(v -> page.getValue() == Page.PAUSE);
        spoofOnlyWorking.setVisibility(v -> page.getValue() == Page.PAUSE && itemSpoof.getValue() != ItemSpoof.OFF);
        switchMode.setVisibility(v -> page.getValue() == Page.PAUSE);
        swingMode.setVisibility(v -> page.getValue() == Page.PAUSE);
        antiWeakness.setVisibility(v -> page.getValue() == Page.PAUSE);
        macePause.setVisibility(v -> page.getValue() == Page.PAUSE);
        pushPause.setVisibility(v -> page.getValue() == Page.PAUSE);
        pushPauseHealth.setVisibility(v -> page.getValue() == Page.PAUSE && pushPause.getValue());
        regearPause.setVisibility(v -> page.getValue() == Page.PAUSE);

        render.setVisibility(v -> page.getValue() == Page.RENDER);
        fill.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        box.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        fadeTime.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        text.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue());
        textColor.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue() && text.getValue());
        textScale.setVisibility(v -> page.getValue() == Page.RENDER && render.getValue() && text.getValue());
    }

    public static ItemStack getSpoofItemStack() {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return null;
        ItemSpoof mode = INSTANCE.itemSpoof.getValue();
        if (mode == ItemSpoof.OFF) return null;
        if (mc.player != null && mc.player.isUsingItem()) return null;
        if (INSTANCE.spoofOnlyWorking.getValue() && INSTANCE.currentPlace == null && INSTANCE.currentPlace2 == null) return null;

        return switch (mode) {
            case EMPTY -> ItemStack.EMPTY;
            case CRYSTAL -> new ItemStack(Items.END_CRYSTAL);
            case TOTEM -> new ItemStack(Items.TOTEM_OF_UNDYING);
            case OFF -> null;
        };
    }

    private boolean shouldPause() {
        if (!multitaskConfig.getValue() && mc.player.isUsingItem()) return true;

        if (macePause.getValue() && MaceGodModule.INSTANCE != null && MaceGodModule.INSTANCE.isEnabled()) {
            return true;
        }

        if (pushPause.getValue() && HoleKickModule.INSTANCE != null && HoleKickModule.INSTANCE.isActive()) {
            double threshold = pushPauseHealth.getValue();
            if (threshold <= -1.0) {
                return true;
            }

            Player target = null;
            List<Player> targetList = getTargets();
            if (!targetList.isEmpty()) {
                target = targetList.get(0);
            }

            if (target == null || health(target) >= threshold) {
                return true;
            }
        }

        if (regearPause.getValue() && AutoRegearModule.INSTANCE != null && AutoRegearModule.INSTANCE.isEnabled()) {
            return true;
        }

        return mc.screen instanceof AbstractContainerScreen<?>;
    }

    private long getSyncedDelay(long baseDelay) {
        if (!tpsSync.getValue()) return baseDelay;
        float tps = Math.max(1.0f, Math.min(20.0f, EventManager.tickRate));
        return (long) (baseDelay * (20.0f / tps));
    }

    @Override
    public void onEnable() {
        isCalculating.set(false);
        currentAttack = null;
        currentPlace = null;
        currentPlace2 = null;
        currentPlaceDamage = 0.0;
        currentPlaceDamage2 = 0.0;
        isCurrentActionFacePlace = false;
        smartUseDouble = false;
        cpsLowTimer.reset();
        cpsHighTimer.reset();
        attackPackets.clear();
        setDeadAt.clear();
        hiddenCrystals.clear();
        fadeAnimations.clear();
        deadCrystals.clear();
        attackTimer.reset();
        facePlaceTimer.reset();
        breakTimeStat.clear();
        highestId = 0;
        lastFrameCalcTime = 0L;
        updateHighestId();
    }

    @Override
    public void onDisable() {
        onEnable();
        if (Booger.rotationManager != null) Booger.rotationManager.cancel(this);
        if (Booger.switchManager != null) Booger.switchManager.revertOwned(this);
    }

    @Override
    public String getDisplayInfo() {
        if (!isEnabled()) return null;
        return DECIMAL.format(breakTimeStat.average()) + "ms, " + cpsStat.getPerSecond() + "cps";
    }

    private void updateHighestId() {
        if (mc.level != null) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity.getId() > highestId) {
                    highestId = entity.getId();
                }
            }
        }
    }

    private boolean isDoubleModeActive() {
        PosMode mode = posMode.getValue();
        if (mode == PosMode.DOUBLE) return true;
        if (mode == PosMode.SINGLE) return false;
        return smartUseDouble;
    }

    private void updateSmartPosMode() {
        if (posMode.getValue() != PosMode.SMART) return;

        int currentCps = cpsStat.getPerSecond();
        long reqDelay = Math.max(0L, smartDelay.getValue());

        if (!smartUseDouble) {
            if (currentAttack != null || currentPlace != null) {
                if (currentCps < smartMinCps.getValue()) {
                    if (reqDelay == 0L || cpsLowTimer.passedMs(reqDelay)) {
                        smartUseDouble = true;
                        cpsHighTimer.reset();
                    }
                } else {
                    cpsLowTimer.reset();
                }
            } else {
                cpsLowTimer.reset();
            }
        } else {
            if (currentCps >= smartMaxCps.getValue()) {
                if (reqDelay == 0L || cpsHighTimer.passedMs(reqDelay)) {
                    smartUseDouble = false;
                    cpsLowTimer.reset();
                }
            } else {
                cpsHighTimer.reset();
            }
        }
    }

    private void requestAsyncCalculation() {
        if (isCalculating.compareAndSet(false, true)) {
            calculationExecutor.execute(() -> {
                try {
                    calculateBestAction();
                } catch (Throwable ignored) {
                } finally {
                    isCalculating.set(false);
                }
            });
        }
    }

    @Subscribe
    public void onRunGameLoop(RunGameLoopEvent.Pre event) {
        if (calcMode.getValue() != CalcMode.FRAME) return;
        if (nullCheck() || mc.player.isSpectator() || shouldPause()) return;

        long now = System.currentTimeMillis();
        if (now - lastFrameCalcTime < FRAME_CALC_MIN_INTERVAL_MS) return;
        lastFrameCalcTime = now;

        updateSmartPosMode();
        requestAsyncCalculation();
    }

    @Subscribe
    public void onPreTick(TickEvent.Pre event) {
        if (nullCheck() || mc.player.isSpectator() || shouldPause()) {
            currentAttack = null;
            currentPlace = null;
            currentPlace2 = null;
            return;
        }

        if (setDead.getValue()) {
            processSetDead();
        }

        crystalsPlacedThisTick = 0;
        updateSmartPosMode();

        if (calcMode.getValue() == CalcMode.TICK) {
            requestAsyncCalculation();
        }

        long adjustedBreakDelay = getSyncedDelay(breakDelay.getValue());
        if (currentAttack != null && (adjustedBreakDelay == 0L || attackTimer.passedMs(adjustedBreakDelay))) {
            EndCrystal crystal = currentAttack;
            attackCrystal(crystal.getId(), breakAim(crystal), () -> {
                if (sequentialMode.getValue() == SequentialMode.STRONG) {
                    triggerSequentialPlace();
                }
            });
            attackTimer.reset();
        }

        triggerSequentialPlace();
    }

    private void triggerSequentialPlace() {
        if (currentPlace != null && crystalsPlacedThisTick < placeLimit.getValue()) {
            if (isCurrentActionFacePlace) {
                long requiredDelay = isTargetLowHealth ? lowHealthDelay.getValue() : normalFaceDelay.getValue();
                if (facePlaceTimer.passedMs(requiredDelay)) {
                    placeCrystal(currentPlace);
                    if (isDoubleModeActive() && currentPlace2 != null && crystalsPlacedThisTick < placeLimit.getValue()) {
                        placeCrystal(currentPlace2);
                    }
                    facePlaceTimer.reset();
                }
            } else {
                placeCrystal(currentPlace);
                if (isDoubleModeActive() && currentPlace2 != null && crystalsPlacedThisTick < placeLimit.getValue()) {
                    placeCrystal(currentPlace2);
                }
            }
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (event.getPacket() instanceof ClientboundSoundPacket soundPkt) {
            if (soundPkt.getSound().value() == SoundEvents.GENERIC_EXPLODE.value()) {
                BlockPos target1 = currentPlace;
                BlockPos target2 = isDoubleModeActive() ? currentPlace2 : null;
                boolean matched = false;

                if (target1 != null) {
                    double d1 = (target1.getX() + 0.5 - soundPkt.getX()) * (target1.getX() + 0.5 - soundPkt.getX())
                            + (target1.getY() + 1.0 - soundPkt.getY()) * (target1.getY() + 1.0 - soundPkt.getY())
                            + (target1.getZ() + 0.5 - soundPkt.getZ()) * (target1.getZ() + 0.5 - soundPkt.getZ());
                    if (d1 <= 144.0) matched = true;
                }
                if (!matched && target2 != null) {
                    double d2 = (target2.getX() + 0.5 - soundPkt.getX()) * (target2.getX() + 0.5 - soundPkt.getX())
                            + (target2.getY() + 1.0 - soundPkt.getY()) * (target2.getY() + 1.0 - soundPkt.getY())
                            + (target2.getZ() + 0.5 - soundPkt.getZ()) * (target2.getZ() + 0.5 - soundPkt.getZ());
                    if (d2 <= 144.0) matched = true;
                }

                if (matched && mc.player != null) {
                    mc.execute(() -> {
                        if (isEnabled() && crystalsPlacedThisTick < placeLimit.getValue()) {
                            triggerSequentialPlace();
                        }
                    });
                    attackPackets.clear();
                }
            }
        }

        if (event.getPacket() instanceof ClientboundAddEntityPacket packet) {
            int entityId = packet.getId();
            if (entityId > highestId) highestId = entityId;

            if (explodeMode.getValue() == ExplodeMode.PACKET && packet.getType() == EntityType.END_CRYSTAL) {
                Vec3 crystalVec = new Vec3(packet.getX(), packet.getY(), packet.getZ());
                if (mc.player != null && mc.player.distanceToSqr(crystalVec) <= breakRange.getValue() * breakRange.getValue()) {

                    boolean validPos = false;
                    if (currentPlace != null) {
                        Vec3 expectedPos1 = new Vec3(currentPlace.getX() + 0.5, currentPlace.getY() + 1.0, currentPlace.getZ() + 0.5);
                        if (crystalVec.distanceToSqr(expectedPos1) <= 1.44) validPos = true;
                    }
                    if (!validPos && isDoubleModeActive() && currentPlace2 != null) {
                        Vec3 expectedPos2 = new Vec3(currentPlace2.getX() + 0.5, currentPlace2.getY() + 1.0, currentPlace2.getZ() + 0.5);
                        if (crystalVec.distanceToSqr(expectedPos2) <= 1.44) validPos = true;
                    }

                    if (currentPlace != null && !validPos) {
                        return;
                    }

                    Vec3 aimTarget = relaxedRotation.getValue()
                            ? new Vec3(Math.floor(packet.getX()) + 0.5, Math.floor(packet.getY()) - 1.0 + 1.0, Math.floor(packet.getZ()) + 0.5)
                            : crystalVec;

                    attackCrystal(entityId, aimTarget, () -> {
                        if (sequentialMode.getValue() == SequentialMode.STRONG) {
                            mc.execute(() -> {
                                if (isEnabled() && crystalsPlacedThisTick < placeLimit.getValue()) {
                                    triggerSequentialPlace();
                                }
                            });
                        }
                    });

                    if (setDead.getValue()) {
                        setDeadAt.put(entityId, System.currentTimeMillis() + Math.max(0L, setDeadTime.getValue()));
                    }
                }
            }
        }

        if (event.getPacket() instanceof ClientboundRemoveEntitiesPacket packet) {
            for (int id : packet.getEntityIds()) {
                Long time = attackPackets.remove(id);
                if (time != null) {
                    cpsStat.count();
                    breakTimeStat.add(System.currentTimeMillis() - time);
                }
                deadCrystals.remove(id);
                hiddenCrystals.remove(id);
                setDeadAt.remove(id);
            }
        }
    }

    @Subscribe
    public void onEntitySpawn(EntitySpawnedEvent event) {
        if (nullCheck() || !(event.getEntity() instanceof EndCrystal crystal)) return;

        boolean match1 = currentPlace != null && (crystal.blockPosition().below().equals(currentPlace) || crystal.getBoundingBox().intersects(new AABB(currentPlace.above())));
        boolean match2 = isDoubleModeActive() && currentPlace2 != null && (crystal.blockPosition().below().equals(currentPlace2) || crystal.getBoundingBox().intersects(new AABB(currentPlace2.above())));

        if (match1 || match2) {
            attackCrystal(crystal.getId(), breakAim(crystal), () -> {
                if (sequentialMode.getValue() == SequentialMode.STRONG) {
                    mc.execute(() -> {
                        if (isEnabled() && crystalsPlacedThisTick < placeLimit.getValue()) {
                            triggerSequentialPlace();
                        }
                    });
                }
            });
            attackTimer.reset();
        }
    }

    private void processSetDead() {
        if (setDeadAt.isEmpty() || mc.level == null) return;
        long now = System.currentTimeMillis();

        List<Integer> toRemove = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : setDeadAt.entrySet()) {
            if (now >= entry.getValue()) {
                int id = entry.getKey();
                toRemove.add(id);
                Entity entity = mc.level.getEntity(id);
                if (entity != null) {
                    if (setDeadType.getValue() == SetDeadMode.KILL || setDeadType.getValue() == SetDeadMode.BOTH) {
                        mc.level.removeEntity(id, Entity.RemovalReason.KILLED);
                    }
                    if (setDeadType.getValue() == SetDeadMode.VISIBILITY || setDeadType.getValue() == SetDeadMode.BOTH) {
                        hiddenCrystals.add(id);
                    }
                }
            }
        }
        toRemove.forEach(setDeadAt::remove);
    }

    private void calculateBestAction() {
        if (mc.level == null || mc.player == null) return;

        List<Player> targets = getTargets();
        if (targets.isEmpty()) {
            currentAttack = null;
            currentPlace = null;
            currentPlace2 = null;
            currentPlaceDamage = 0.0;
            currentPlaceDamage2 = 0.0;
            isCurrentActionFacePlace = false;
            return;
        }

        Player primaryTarget = targets.get(0);
        float targetHp = health(primaryTarget);
        boolean lowHp = targetHp <= faceHealth.getValue();
        this.isTargetLowHealth = lowHp;

        boolean dbg = faceDebug.getValue();
        if (dbg) {
            dbgScanned = 0; dbgNoBase = 0; dbgEntBlocked = 0; dbgSelfSkip = 0;
            dbgTrackA = 0; dbgTrackB = 0; dbgWeak = 0; dbgZero = 0;
            dbgBreakCands = 0; dbgBreakSelfSkip = 0; dbgAttacked = 0;
            dbgMaxDmg = 0.0; dbgMaxNormalDmg = 0.0; dbgMaxFaceDmg = 0.0; dbgBestBreakDmg = 0.0;
            dbgBestPos = null; dbgBestExplosion = null;
            dbgFirstPos = null; dbgFirstExplosion = null;
        }

        EndCrystal bestAttack = null;
        double bestBreakDmg = 0.0;

        try {
            for (Entity entity : mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(breakRange.getValue()), Entity::isAlive)) {
                if (deadCrystals.contains(entity.getId()) || hiddenCrystals.contains(entity.getId())) continue;
                if (mc.player.distanceToSqr(entity) > breakRange.getValue() * breakRange.getValue()) continue;

                AABB selfBox = predictedBox(mc.player, selfTicks(breakTicks.getValue()));
                float selfDamage = AutoCrystalDamage.calculate(mc.level, mc.player, selfBox, entity.position(), null, false);
                if (selfDamage > maxSelfDamage.getValue()) {
                    if (dbg) dbgBreakSelfSkip++;
                    continue;
                }
                if (dbg) dbgBreakCands++;

                for (Player target : targets) {
                    AABB targetBox = predictedBox(target, breakTicks.getValue());
                    float damage = AutoCrystalDamage.calculate(mc.level, target, targetBox, entity.position(), null, false);
                    if (dbg && damage > dbgBestBreakDmg) dbgBestBreakDmg = damage;

                    double requiredDmg = minDamage.getValue();
                    if (facePlace.getValue()) {
                        requiredDmg = minFaceDamage.getValue();
                    }

                    if (damage >= requiredDmg && damage > bestBreakDmg) {
                        bestBreakDmg = damage;
                        bestAttack = (EndCrystal) entity;
                    }
                }
            }
        } catch (Exception ignored) {}

        BlockPos bestNormalPlace1 = null;
        double maxNormalScore1 = -9999.0;
        double bestNormalDmg1 = 0.0;

        BlockPos bestNormalPlace2 = null;
        double maxNormalScore2 = -9999.0;
        double bestNormalDmg2 = 0.0;

        BlockPos bestFacePlace1 = null;
        double maxFaceDmg1 = 0.0;

        BlockPos bestFacePlace2 = null;
        double maxFaceDmg2 = 0.0;

        try {
            BlockPos playerPos = mc.player.blockPosition();
            int radius = (int) Math.ceil(placeRange.getValue());
            double placeRangeSqr = placeRange.getValue() * placeRange.getValue();
            Vec3 eyePos = mc.player.getEyePosition();

            for (int x = -radius; x <= radius; x++) {
                for (int y = -radius; y <= radius; y++) {
                    for (int z = -radius; z <= radius; z++) {
                        BlockPos pos = playerPos.offset(x, y, z);
                        if (eyePos.distanceToSqr(Vec3.atCenterOf(pos)) > placeRangeSqr) continue;
                        if (dbg) dbgScanned++;

                        if (!canUseOnBlock(pos)) {
                            if (dbg) {
                                BlockState dbgState = mc.level.getBlockState(pos);
                                if (dbgState.is(Blocks.OBSIDIAN) || dbgState.is(Blocks.BEDROCK)) dbgEntBlocked++;
                                else dbgNoBase++;
                            }
                            continue;
                        }

                        Vec3 crystalVec = new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                        AABB selfBox = predictedBox(mc.player, selfTicks(placeTicks.getValue()));
                        float selfDamage = AutoCrystalDamage.calculate(mc.level, mc.player, selfBox, crystalVec, null, false);
                        if (selfDamage > maxSelfDamage.getValue()) {
                            if (dbg) dbgSelfSkip++;
                            continue;
                        }

                        for (Player target : targets) {
                            AABB targetBox = predictedBox(target, placeTicks.getValue());
                            float damage = AutoCrystalDamage.calculate(mc.level, target, targetBox, crystalVec, null, false);
                            if (dbg) {
                                if (dbgFirstPos == null) {
                                    dbgFirstPos = pos;
                                    dbgFirstExplosion = crystalVec;
                                }
                                if (damage > dbgMaxDmg) {
                                    dbgMaxDmg = damage;
                                    dbgBestPos = pos;
                                    dbgBestExplosion = crystalVec;
                                }
                                if (damage >= minDamage.getValue()) {
                                    dbgTrackA++;
                                    if (damage > dbgMaxNormalDmg) dbgMaxNormalDmg = damage;
                                } else if (facePlace.getValue() && damage >= minFaceDamage.getValue()) {
                                    dbgTrackB++;
                                    if (damage > dbgMaxFaceDmg) dbgMaxFaceDmg = damage;
                                } else if (damage > 0.0f) {
                                    dbgWeak++;
                                } else {
                                    dbgZero++;
                                }
                            }

                            if (damage >= minDamage.getValue()) {
                                double score = damage;

                                if (score > maxNormalScore1) {
                                    if (bestNormalPlace1 != null && isValidDoublePos(pos, bestNormalPlace1)) {
                                        maxNormalScore2 = maxNormalScore1;
                                        bestNormalPlace2 = bestNormalPlace1;
                                        bestNormalDmg2 = bestNormalDmg1;
                                    }
                                    maxNormalScore1 = score;
                                    bestNormalPlace1 = pos;
                                    bestNormalDmg1 = damage;
                                } else if (score > maxNormalScore2) {
                                    if (bestNormalPlace1 == null || isValidDoublePos(bestNormalPlace1, pos)) {
                                        maxNormalScore2 = score;
                                        bestNormalPlace2 = pos;
                                        bestNormalDmg2 = damage;
                                    }
                                }
                            }

                            if (facePlace.getValue() && damage >= minFaceDamage.getValue() && damage < minDamage.getValue()) {
                                if (damage > maxFaceDmg1) {
                                    if (bestFacePlace1 != null && isValidDoublePos(pos, bestFacePlace1)) {
                                        maxFaceDmg2 = maxFaceDmg1;
                                        bestFacePlace2 = bestFacePlace1;
                                    }
                                    maxFaceDmg1 = damage;
                                    bestFacePlace1 = pos;
                                } else if (damage > maxFaceDmg2) {
                                    if (bestFacePlace1 == null || isValidDoublePos(bestFacePlace1, pos)) {
                                        maxFaceDmg2 = damage;
                                        bestFacePlace2 = pos;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        boolean doubleActive = isDoubleModeActive();

        if (bestNormalPlace1 != null) {
            currentPlace = bestNormalPlace1;
            currentPlaceDamage = bestNormalDmg1;

            if (doubleActive && bestNormalPlace2 != null) {
                currentPlace2 = bestNormalPlace2;
                currentPlaceDamage2 = bestNormalDmg2;
            } else {
                currentPlace2 = null;
                currentPlaceDamage2 = 0.0;
            }
            isCurrentActionFacePlace = false;
        } else if (facePlace.getValue() && bestFacePlace1 != null) {
            currentPlace = bestFacePlace1;
            currentPlaceDamage = maxFaceDmg1;

            if (doubleActive && bestFacePlace2 != null) {
                currentPlace2 = bestFacePlace2;
                currentPlaceDamage2 = maxFaceDmg2;
            } else {
                currentPlace2 = null;
                currentPlaceDamage2 = 0.0;
            }
            isCurrentActionFacePlace = true;
        } else {
            currentPlace = null;
            currentPlaceDamage = 0.0;
            currentPlace2 = null;
            currentPlaceDamage2 = 0.0;
            isCurrentActionFacePlace = false;
        }

        currentAttack = bestAttack;

        if (dbg) {
            sendFaceDebug(primaryTarget, bestNormalPlace1, bestNormalDmg1, bestFacePlace1, maxFaceDmg1);
        }
    }

    private void sendFaceDebug(Player primary, BlockPos normalPos, double normalDmg, BlockPos facePos, double faceDmg) {
        long now = System.currentTimeMillis();
        if (now - lastFaceDebugLog < FACE_DEBUG_INTERVAL_MS) return;
        lastFaceDebugLog = now;

        String verdict;
        String extra;
        if (normalPos != null) {
            verdict = "NORMAL";
            extra = normalPos.toShortString() + " dmg=" + DECIMAL.format(normalDmg);
        } else if (facePos != null) {
            verdict = "FACEPLACE";
            extra = facePos.toShortString() + " dmg=" + DECIMAL.format(faceDmg);
        } else {
            verdict = "NONE";
            String hint;
            if (dbgScanned == 0) hint = "no pos in range";
            else if (dbgNoBase + dbgEntBlocked >= dbgScanned) hint = "all pos unusable (noBase/entBlk)";
            else if (dbgSelfSkip > 0 && dbgNoBase + dbgEntBlocked + dbgSelfSkip >= dbgScanned) hint = "usable pos all self-blocked";
            else if (dbgMaxDmg <= 0.0) hint = "all dmg=0 (exposure/wrong box)";
            else if (!facePlace.getValue()) hint = "facePlace off";
            else if (dbgMaxDmg < minFaceDamage.getValue()) hint = "max dmg < minFace (" + DECIMAL.format(dbgMaxDmg) + ")";
            else hint = "no pos passed gates";
            extra = "(" + hint + ")";
        }

        String predState = prediction.getValue()
                ? "on(p" + placeTicks.getValue() + "/b" + breakTicks.getValue() + ",snap="
                + (CrystalPrediction.hasTrackedSnapshot(primary, placeTicks.getValue()) ? "Y" : "N") + ")"
                : "off";

        String snapInfo = "";
        if (prediction.getValue()) {
            AABB rawSnap = RemotePredictionTracker.box(primary, placeTicks.getValue());
            if (rawSnap == null) {
                snapInfo = " snapBox=none";
            } else {
                double snapX = (rawSnap.minX + rawSnap.maxX) * 0.5;
                double snapZ = (rawSnap.minZ + rawSnap.maxZ) * 0.5;
                double offX = snapX - primary.getX();
                double offY = rawSnap.minY - primary.getY();
                double offZ = snapZ - primary.getZ();
                boolean embedded = mc.level != null
                        && mc.level.getBlockState(BlockPos.containing(snapX, rawSnap.minY + 0.1, snapZ)).blocksMotion();
                snapInfo = " snapBox off=(" + DECIMAL.format(offX) + "," + DECIMAL.format(offY) + "," + DECIMAL.format(offZ) + ")"
                        + " inBlock=" + (embedded ? 1 : 0);
            }
        }

        String compareInfo = "";
        BlockPos cmpPos = dbgBestPos != null ? dbgBestPos : dbgFirstPos;
        Vec3 cmpExplosion = dbgBestExplosion != null ? dbgBestExplosion : dbgFirstExplosion;
        if (cmpPos != null && cmpExplosion != null) {
            AABB snapBox = prediction.getValue() ? RemotePredictionTracker.box(primary, placeTicks.getValue()) : null;
            float realDmg = AutoCrystalDamage.calculate(mc.level, primary, primary.getBoundingBox(),
                    cmpExplosion, null, false);
            compareInfo = " | cmp pos=" + cmpPos.toShortString()
                    + " snapDmg=" + DECIMAL.format(dbgMaxDmg) + " realDmg=" + DECIMAL.format(realDmg)
                    + (snapBox != null ? " snapBB=" + fmtBox(snapBox) : "")
                    + " realBB=" + fmtBox(primary.getBoundingBox());
        }

        String feetInfo = "";
        if (mc.level != null) {
            feetInfo = " feet=" + blockKey(mc.level.getBlockState(primary.blockPosition()))
                    + " floor=" + blockKey(mc.level.getBlockState(primary.blockPosition().below()));
        }

        MobEffectInstance resistance = primary.getEffect(MobEffects.RESISTANCE);
        String globalInfo = " diff=" + (mc.level == null ? "?" : mc.level.getDifficulty().name())
                + " res=" + (resistance == null ? -1 : resistance.getAmplifier());

        long faceReq = isTargetLowHealth ? lowHealthDelay.getValue() : normalFaceDelay.getValue();
        long faceIn = Math.max(0L, faceReq - facePlaceTimer.getPassedTimeMs());

        String line = "[CA-face] tgt=" + primary.getName().getString()
                + " hp=" + DECIMAL.format(health(primary)) + "/" + DECIMAL.format(faceHealth.getValue())
                + " lowHp=" + (isTargetLowHealth ? 1 : 0)
                + " | face=" + (facePlace.getValue() ? 1 : 0)
                + " minD=" + minDamage.getValue() + " minF=" + minFaceDamage.getValue()
                + " | pred=" + predState + snapInfo + feetInfo + globalInfo + compareInfo
                + " | brk cand=" + dbgBreakCands + " selfSkip=" + dbgBreakSelfSkip
                + " best=" + DECIMAL.format(dbgBestBreakDmg)
                + " need=" + (facePlace.getValue() ? minFaceDamage.getValue() : minDamage.getValue())
                + " atk=" + dbgAttacked
                + " | place scan=" + dbgScanned + " noBase=" + dbgNoBase + " entBlk=" + dbgEntBlocked
                + " selfSkip=" + dbgSelfSkip
                + " A=" + dbgTrackA + "(" + DECIMAL.format(dbgMaxNormalDmg) + ")"
                + " B=" + dbgTrackB + "(" + DECIMAL.format(dbgMaxFaceDmg) + ")"
                + " weak=" + dbgWeak + " zero=" + dbgZero + " maxSeen=" + DECIMAL.format(dbgMaxDmg)
                + " | exe calls=" + dbgPlaceCalls + " blk=" + dbgPlaceBlocked + " noSide=" + dbgPlaceNoSide
                + " swFail=" + dbgPlaceSwitchFail + " sent=" + dbgPlaceSent
                + " faceIn=" + faceIn + "/" + faceReq + "ms"
                + " => " + verdict + " " + extra;
        ChatUtil.sendClientSideMessage(Component.literal(line).withStyle(ChatFormatting.GRAY),
                SimpleSignature.fromInt(FACE_DEBUG_SIG));

        dbgPlaceCalls = 0;
        dbgPlaceBlocked = 0;
        dbgPlaceNoSide = 0;
        dbgPlaceSwitchFail = 0;
        dbgPlaceSent = 0;
    }

    private static String fmtBox(AABB box) {
        return DECIMAL.format(box.minX) + "/" + DECIMAL.format(box.minY) + "/" + DECIMAL.format(box.minZ)
                + ">" + DECIMAL.format(box.maxX) + "/" + DECIMAL.format(box.maxY) + "/" + DECIMAL.format(box.maxZ);
    }

    private static Color withAlpha(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor))));
    }

    private static String blockKey(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private boolean isValidDoublePos(BlockPos pos1, BlockPos pos2) {
        if (pos1 == null || pos2 == null) return false;
        if (pos1.equals(pos2)) return false;

        int dx = Math.abs(pos1.getX() - pos2.getX());
        int dz = Math.abs(pos1.getZ() - pos2.getZ());
        int dy = Math.abs(pos1.getY() - pos2.getY());

        if (dx == 0 && dz == 0 && dy < 3) return false;

        return Math.max(dx, dz) >= 2;
    }

    private void attackCrystal(int crystalId, Vec3 crystalCenter) {
        attackCrystal(crystalId, crystalCenter, null);
    }

    private void attackCrystal(int crystalId, Vec3 crystalCenter, Runnable postAction) {
        Runnable action = () -> {
            boolean requireSword = antiWeakness.getValue() && mc.player.hasEffect(MobEffects.WEAKNESS);
            if (requireSword) {
                SwitchManager.Lease lease = Booger.switchManager.switchToOwned(
                        stack -> stack.is(ItemTags.SWORDS),
                        resolveSwitchMode(), this);
                if (lease.isUsable()) {
                    try {
                        sendAttack(crystalId);
                    } finally {
                        Booger.switchManager.revert(lease);
                    }
                }
            } else {
                sendAttack(crystalId);
            }
            if (faceDebug.getValue()) dbgAttacked++;
            if (postAction != null) {
                postAction.run();
            }
        };

        executeWithRotation(crystalCenter, action);
    }

    private void sendAttack(int crystalId) {
        for (int i = 0; i < attackAttempts.getValue(); i++) {
            mc.player.connection.send(ServerboundInteractPacketFactory.createAttack(crystalId, false));
            swing(InteractionHand.MAIN_HAND);
        }
        deadCrystals.add(crystalId);
        attackPackets.put(crystalId, System.currentTimeMillis());

        if (setDead.getValue()) {
            setDeadAt.put(crystalId, System.currentTimeMillis() + Math.max(0L, setDeadTime.getValue()));
        }
    }

    private void placeCrystal(BlockPos pos) {
        if (pos == null || Booger.switchManager == null || mc.level == null) return;
        if (!mc.isSameThread()) {
            mc.execute(() -> placeCrystal(pos));
            return;
        }
        boolean dbg = faceDebug.getValue();
        if (dbg) dbgPlaceCalls++;

        List<EndCrystal> blockingCrystals = mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(pos.above()), Entity::isAlive);
        if (!blockingCrystals.isEmpty()) {
            if (dbg) dbgPlaceBlocked++;
            if (!breakBlockingCrystal.getValue()) return;
            EndCrystal blocking = blockingCrystals.get(0);
            if (!hiddenCrystals.contains(blocking.getId()) && !deadCrystals.contains(blocking.getId())) {
                attackCrystal(blocking.getId(), breakAim(blocking));
                attackTimer.reset();
                hiddenCrystals.add(blocking.getId());
            }
            return;
        }

        BlockHitResult hit = new BlockHitResult(new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5), Direction.UP, pos, false);

        Runnable action = () -> {
            SwitchManager.Lease crystalLease = Booger.switchManager.switchToOwned(s -> s.is(Items.END_CRYSTAL), resolveSwitchMode(), this);
            if (crystalLease.isUsable()) {
                try {
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                    swing(InteractionHand.MAIN_HAND);
                    crystalsPlacedThisTick++;
                    if (faceDebug.getValue()) dbgPlaceSent++;

                    double recordedDmg = pos.equals(currentPlace) ? currentPlaceDamage : currentPlaceDamage2;
                    fadeAnimations.put(pos, new FadeAnimation(System.currentTimeMillis(), recordedDmg));

                    runExtendPrediction();
                } finally {
                    Booger.switchManager.revert(crystalLease);
                }
            } else {
                if (faceDebug.getValue()) dbgPlaceSwitchFail++;
            }
        };

        Vec3 aim = new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
        executeWithRotation(aim, action);
    }

    private void runExtendPrediction() {
        if (!idPredict.getValue() || mc.player == null || mc.player.connection == null || highestId <= 0) return;

        int packetCount = predictPackets.getValue();
        int offsetVal = predictOffset.getValue();

        for (int i = 0; i < packetCount; i++) {
            int predictedId = highestId + offsetVal + i + 1;
            Entity entity = mc.level != null ? mc.level.getEntity(predictedId) : null;
            if (entity != null && !(entity instanceof EndCrystal)) continue;

            mc.player.connection.send(ServerboundInteractPacketFactory.createAttack(predictedId, false));
            swing(InteractionHand.MAIN_HAND);
            deadCrystals.add(predictedId);
            attackPackets.put(predictedId, System.currentTimeMillis());
        }
    }

    private void executeWithRotation(Vec3 aim, Runnable action) {
        if (action == null) return;
        AntiCheatModule.RotateMode mode = resolveRotateMode();
        if (aim == null || mode == AntiCheatModule.RotateMode.NONE || Booger.rotationManager == null) {
            action.run();
            return;
        }

        if (mode == AntiCheatModule.RotateMode.C06) {
            Booger.rotationManager.rotateC06(Angles.pos(aim), 600, action);
            return;
        }

        Booger.rotationManager.silent(Angles.pos(aim), action, mode);
    }

    private Vec3 breakAim(EndCrystal crystal) {
        if (crystal == null) return null;
        if (!relaxedRotation.getValue()) {
            return crystal.getBoundingBox().getCenter();
        }
        BlockPos base = crystal.blockPosition().below();
        return new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
    }

    public boolean canUseOnBlock(BlockPos pos) {
        return canPlaceCrystal(pos, protocolPlace.getValue());
    }

    private boolean canPlaceCrystal(BlockPos pos, boolean protocol) {
        BlockState baseState = mc.level.getBlockState(pos);
        if (!baseState.is(Blocks.OBSIDIAN) && !baseState.is(Blocks.BEDROCK)) return false;

        BlockPos crystalSpace = pos.above();
        BlockState spaceState = mc.level.getBlockState(crystalSpace);
        if (!spaceState.isAir() && !spaceState.is(Blocks.FIRE)) return false;

        if (protocol && !mc.level.getBlockState(pos.above(2)).isAir()) return false;

        double minX = pos.getX();
        double minY = pos.getY() + 1.0;
        double minZ = pos.getZ();
        double maxX = pos.getX() + 1.0;
        double maxY = pos.getY() + (protocol ? 3.0 : 2.0);
        double maxZ = pos.getZ() + 1.0;

        AABB crystalBox = new AABB(minX, minY, minZ, maxX, maxY, maxZ);

        for (Entity entity : mc.level.getEntitiesOfClass(Entity.class, crystalBox, Entity::isAlive)) {
            if (hiddenCrystals.contains(entity.getId())) continue;
            if (entity instanceof ExperienceOrb) continue;

            if (entity instanceof EndCrystal) {
                if (breakBlockingCrystal.getValue()) continue;
                return false;
            }

            if (entity instanceof ItemEntity) {
                if (itemBlocking.getValue()) return false;
                continue;
            }

            if (entity.getBoundingBox().intersects(crystalBox)) {
                return false;
            }
        }
        return true;
    }

    private static final CrystalPrediction.Settings PREDICTION_SETTINGS =
            new CrystalPrediction.Settings(true, 1.0, 1.0, 1.0);

    private AABB predictedBox(Player player, int ticks) {
        if (player == null || !prediction.getValue() || ticks <= 0) {
            return player == null ? null : player.getBoundingBox();
        }
        int clamped = ticks >= 7 ? 7 : Math.max(0, ticks);
        AABB box = CrystalPrediction.predict(mc.level, player, clamped, PREDICTION_SETTINGS);
        return box == null ? player.getBoundingBox() : box;
    }

    private int selfTicks(int ticks) {
        return self.getValue() ? ticks : 0;
    }

    private float health(LivingEntity player) {
        return player.getHealth() + player.getAbsorptionAmount();
    }

    private void swing(InteractionHand hand) {
        switch (swingMode.getValue()) {
            case NONE -> {}
            case MAIN -> mc.player.swing(InteractionHand.MAIN_HAND);
            case OFF -> mc.player.swing(InteractionHand.OFF_HAND);
            case PACKET -> mc.player.connection.send(new ServerboundSwingPacket(hand));
            case AUTO -> mc.player.swing(hand);
        }
    }

    private List<Player> getTargets() {
        List<Player> list = new ArrayList<>();
        double rangeSqr = targetRange.getValue() * targetRange.getValue();
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            if (Booger.friendManager != null && Booger.friendManager.isFriend(p)) continue;
            if (mc.player.distanceToSqr(p) <= rangeSqr) {
                list.add(p);
            }
        }
        return list;
    }

    private AntiCheatModule.RotateMode resolveRotateMode() {
        RotateMode c = rotateMode.getValue();
        if (c == RotateMode.DEFAULT) return AntiCheatModule.RotateMode.NONE;
        return switch (c) {
            case SMOOTH -> AntiCheatModule.RotateMode.SMOOTH;
            case ONTICK -> AntiCheatModule.RotateMode.ONTICK;
            case C06 -> AntiCheatModule.RotateMode.C06;
            case NONE, DEFAULT -> AntiCheatModule.RotateMode.NONE;
        };
    }

    private AntiCheatModule.SwitchMode resolveSwitchMode() {
        SwitchMode c = switchMode.getValue();
        if (c == SwitchMode.DEFAULT) return AntiCheatModule.SwitchMode.NONE;
        return switch (c) {
            case NORMAL -> AntiCheatModule.SwitchMode.NORMAL;
            case SILENT -> AntiCheatModule.SwitchMode.SILENT;
            case INVENTORY -> AntiCheatModule.SwitchMode.INVENTORY;
            case NONE, DEFAULT -> AntiCheatModule.SwitchMode.NONE;
        };
    }

    @Subscribe
    public void onRender3D(Render3DEvent event) {
        if (!render.getValue() || mc.level == null) return;
        long now = System.currentTimeMillis();
        long fadeDur = fadeTime.getValue();

        if (fadeDur <= 0) {
            if (currentPlace != null) drawPlace(event, currentPlace, currentPlaceDamage, 1.0f);
            if (isDoubleModeActive() && currentPlace2 != null) {
                drawPlace(event, currentPlace2, currentPlaceDamage2, 1.0f);
            }
            return;
        }

        if (currentPlace != null) {
            fadeAnimations.put(currentPlace, new FadeAnimation(now, currentPlaceDamage));
        }
        if (isDoubleModeActive() && currentPlace2 != null) {
            fadeAnimations.put(currentPlace2, new FadeAnimation(now, currentPlaceDamage2));
        }

        fadeAnimations.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey();
            FadeAnimation anim = entry.getValue();
            long elapsed = now - anim.startTime;
            if (elapsed >= fadeDur) return true;

            float percent = 1.0f - ((float) elapsed / fadeDur);
            float alphaFactor = (float) Math.sin(percent * Math.PI / 2.0);
            drawPlace(event, pos, anim.damage, alphaFactor);
            return false;
        });
    }

    private void drawPlace(Render3DEvent event, BlockPos pos, double damage, float alphaFactor) {
        RenderUtil.drawBoxFilled(event.getMatrix(), new AABB(pos), withAlpha(fill.getValue(), alphaFactor));
        RenderUtil.drawBox(event.getMatrix(), new AABB(pos), withAlpha(box.getValue(), alphaFactor), 1.0f);

        if (text.getValue() && damage > 0) {
            Color c = textColor.getValue();
            int alpha = Math.max(0, Math.min(255, Math.round(c.getAlpha() * alphaFactor)));
            RenderUtil.drawText3D(
                    new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5),
                    DECIMAL.format(damage),
                    textScale.getValue().floatValue(),
                    7.0f,
                    (alpha << 24) | (c.getRGB() & 0x00FFFFFF), true);
        }
    }

    private static class FadeAnimation {
        final long startTime;
        final double damage;
        FadeAnimation(long startTime, double damage) {
            this.startTime = startTime;
            this.damage = damage;
        }
    }
}
