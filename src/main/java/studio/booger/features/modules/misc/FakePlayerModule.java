package studio.booger.features.modules.misc;

import com.mojang.authlib.GameProfile;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.event.system.Subscribe;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class FakePlayerModule extends Module {

    public static final UUID FAKE_UUID = UUID.fromString("66666666-6666-6666-6666-666666666666");

    public static FakePlayerModule INSTANCE;
    private static FakePlayerEntity fakePlayer;

    public final Setting<String> name = str("Name", "FakePlayer");
    public final Setting<Boolean> damage = bool("Damage", true);
    public final Setting<Boolean> autoTotem = bool("AutoTotem", true);
    public final Setting<Boolean> record = bool("Record", false);
    public final Setting<Boolean> play = bool("Play", false);

    private final List<PlayerState> positions = new ArrayList<>();
    private int movementTick;
    private int damageCooldown;
    private boolean lastRecordValue;

    public FakePlayerModule() {
        super("FakePlayer", "Spawns a local player copy with damage simulation and movement playback.", Category.MISC);
        INSTANCE = this;
    }

    @Override
    public String getDisplayInfo() {
        return name.getValue();
    }

    @Override
    public String getInfo() {
        return name.getValue();
    }

    @Override
    public void onEnable() {
        if (nullCheck()) {
            disable();
            return;
        }

        removeFakePlayer();
        fakePlayer = new FakePlayerEntity(mc.player, name.getValue());
        mc.level.addEntity(fakePlayer);
        movementTick = 0;
        damageCooldown = 0;
    }

    @Override
    public void onTick() {
        FakePlayerEntity player = fakePlayer;
        if (nullCheck() || player == null || mc.level.getEntity(player.getId()) != player) {
            if (isEnabled()) disable();
            return;
        }

        if (damageCooldown > 0) damageCooldown--;

        if (autoTotem.getValue()) {
            equipTotems(player);
        }

        if (record.getValue() && !lastRecordValue) {
            positions.clear();
            movementTick = 0;
        }
        lastRecordValue = record.getValue();

        if (record.getValue()) {
            positions.add(PlayerState.capture(mc.player));
        }

        if (play.getValue() && !positions.isEmpty()) {
            PlayerState state = positions.get(movementTick);
            state.apply(player);
            movementTick = (movementTick + 1) % positions.size();
        } else if (!play.getValue()) {
            movementTick = 0;
        }
    }

    @Override
    public void onDisable() {
        removeFakePlayer();
        movementTick = 0;
        damageCooldown = 0;
    }

    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        FakePlayerEntity player = fakePlayer;
        if (nullCheck() || player == null || damageCooldown > 0
                || !(event.getPacket() instanceof ServerboundInteractPacket packet)
                || packet.action.getType() != ServerboundInteractPacket.ActionType.ATTACK
                || packet.entityId != player.getId()) {
            return;
        }

        boolean critical = isCriticalHit();
        mc.level.playLocalSound(player, SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0f, 1.0f);
        if (critical) {
            mc.level.playLocalSound(player, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.0f);
            mc.player.crit(player);
        }

        applyDamage(calculateAttackDamage(critical));
    }

    @Subscribe
    private void onPacketReceive(PacketEvent.Receive event) {
        FakePlayerEntity player = fakePlayer;
        if (nullCheck() || !damage.getValue() || player == null || damageCooldown > 0
                || !(event.getPacket() instanceof ClientboundExplodePacket explosion)) {
            return;
        }

        Vec3 center = explosion.center();
        if (center.distanceToSqr(player.position()) > 100.0) return;

        applyDamage(calculateExplosionDamage(center, player));
    }

    public static boolean isFakePlayer(Entity entity) {
        return entity instanceof Player player && FAKE_UUID.equals(player.getGameProfile().id());
    }

    public static FakePlayerEntity getFakePlayer() {
        return fakePlayer;
    }

    private void equipTotems(FakePlayerEntity player) {
        if (!player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
        if (!player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
    }

    private float calculateAttackDamage(boolean critical) {
        float charge = mc.player.getAttackStrengthScale(0.5f);
        float base = (float) mc.player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        MobEffectInstance strength = mc.player.getEffect(MobEffects.STRENGTH);
        if (strength != null) {
            base += 3.0f * (strength.getAmplifier() + 1);
        }

        float damage = base * (0.2f + charge * charge * 0.8f);
        int sharpness = enchantmentLevel(mc.player.getMainHandItem(), Enchantments.SHARPNESS);
        if (sharpness > 0) {
            damage += (1.0f + 0.5f * (sharpness - 1)) * charge;
        }
        if (critical) damage *= 1.5f;
        return reduceDamage(damage, fakePlayer, false);
    }

    private boolean isCriticalHit() {
        return mc.player.getAttackStrengthScale(0.5f) > 0.9f
                && mc.player.fallDistance > 0.0f
                && !mc.player.onGround()
                && !mc.player.isInWater()
                && !mc.player.isInLava()
                && !mc.player.hasEffect(MobEffects.BLINDNESS)
                && !mc.player.isPassenger();
    }

    private float calculateExplosionDamage(Vec3 center, LivingEntity target) {
        if (target instanceof Player player && player.isCreative()) return 0.0f;

        final float radius = 6.0f;
        Vec3 feet = new Vec3(
                Mth.lerp(0.5, target.getBoundingBox().minX, target.getBoundingBox().maxX),
                target.getBoundingBox().minY,
                Mth.lerp(0.5, target.getBoundingBox().minZ, target.getBoundingBox().maxZ)
        );
        double distance = feet.distanceTo(center);
        if (distance > radius) return 0.0f;

        float exposure = explosionExposure(center, target.getBoundingBox());
        double impact = (1.0 - distance / radius) * exposure;
        float damage = (int) ((impact * impact + impact) * 0.5 * 7.0 * radius + 1.0);
        return reduceDamage(damage, target, true);
    }

    private float explosionExposure(Vec3 explosion, AABB box) {
        double xStep = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double yStep = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double zStep = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        if (xStep <= 0.0 || yStep <= 0.0 || zStep <= 0.0) return 0.0f;

        double xOffset = (1.0 - Math.floor(1.0 / xStep) * xStep) * 0.5;
        double zOffset = (1.0 - Math.floor(1.0 / zStep) * zStep) * 0.5;
        int misses = 0;
        int samples = 0;

        for (double x = 0.0; x <= 1.0; x += xStep) {
            for (double y = 0.0; y <= 1.0; y += yStep) {
                for (double z = 0.0; z <= 1.0; z += zStep) {
                    Vec3 sample = new Vec3(
                            Mth.lerp(x, box.minX, box.maxX) + xOffset,
                            Mth.lerp(y, box.minY, box.maxY),
                            Mth.lerp(z, box.minZ, box.maxZ) + zOffset
                    );
                    if (raycast(sample, explosion) == HitResult.Type.MISS) misses++;
                    samples++;
                }
            }
        }
        return samples == 0 ? 0.0f : (float) misses / samples;
    }

    private HitResult.Type raycast(Vec3 start, Vec3 end) {
        BlockHitResult result = BlockGetter.traverseBlocks(start, end, mc.level,
                (level, pos) -> {
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock().getExplosionResistance() < 600.0f) return null;
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    return shape.clip(start, end, pos);
                },
                level -> null);
        return result == null ? HitResult.Type.MISS : result.getType();
    }

    private float reduceDamage(float damage, LivingEntity target, boolean explosion) {
        if (explosion) {
            Difficulty difficulty = mc.level.getDifficulty();
            if (difficulty == Difficulty.EASY) {
                damage = Math.min(damage * 0.5f + 1.0f, damage);
            } else if (difficulty == Difficulty.HARD) {
                damage *= 1.5f;
            }
        }

        float armor = target.getArmorValue();
        float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float armorFactor = Mth.clamp(armor - damage / (2.0f + toughness / 4.0f), armor * 0.2f, 20.0f);
        damage *= 1.0f - armorFactor / 25.0f;

        MobEffectInstance resistance = target.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) {
            damage *= 1.0f - (resistance.getAmplifier() + 1) * 0.2f;
        }

        int protection = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = target.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            protection += enchantmentLevel(stack, Enchantments.PROTECTION);
            if (explosion) protection += enchantmentLevel(stack, Enchantments.BLAST_PROTECTION) * 2;
        }
        damage *= 1.0f - Mth.clamp(protection * 0.04f, 0.0f, 0.80f);
        return Math.max(damage, 0.0f);
    }

    private static int enchantmentLevel(ItemStack stack,
                                        ResourceKey<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        if (stack.isEmpty()) return 0;
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(enchantment)) return entry.getIntValue();
        }
        return 0;
    }

    private void applyDamage(float amount) {
        FakePlayerEntity player = fakePlayer;
        if (player == null || amount <= 0.0f) return;

        player.animateHurt(0.0f);
        float absorption = player.getAbsorptionAmount();
        if (absorption >= amount) {
            player.setAbsorptionAmount(absorption - amount);
        } else {
            player.setAbsorptionAmount(0.0f);
            player.setHealth(player.getHealth() - (amount - absorption));
        }
        damageCooldown = 10;

        if (player.getHealth() <= 0.0f && consumeTotem(player)) {

            player.setHealth(10.0f);
            player.setAbsorptionAmount(0.0f);
            player.handleEntityEvent(EntityEvent.PROTECTED_FROM_DEATH);

            EVENT_BUS.post(new studio.booger.event.impl.entity.TotemEvent(player));
        }
    }

    private boolean consumeTotem(FakePlayerEntity player) {
        if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            return true;
        }
        if (player.getMainHandItem().is(Items.TOTEM_OF_UNDYING)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            return true;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
                player.getInventory().removeItem(slot, 1);
                return true;
            }
        }
        return false;
    }

    private static void removeFakePlayer() {
        FakePlayerEntity player = fakePlayer;
        fakePlayer = null;
        if (player == null) return;

        if (mc.level != null && mc.level.getEntity(player.getId()) == player) {
            mc.level.removeEntity(player.getId(), Entity.RemovalReason.KILLED);
        } else {
            player.discard();
        }
    }

    public static final class FakePlayerEntity extends RemotePlayer {
        private FakePlayerEntity(Player source, String name) {
            super((ClientLevel) source.level(), new GameProfile(FAKE_UUID, name));
            copyPosition(source);
            setYRot(source.getYRot());
            setXRot(source.getXRot());
            setYHeadRot(source.getYHeadRot());
            setYBodyRot(source.yBodyRot);
            setOnGround(source.onGround());
            setShiftKeyDown(source.isShiftKeyDown());
            setSprinting(source.isSprinting());
            setPose(source.getPose());
            setSharedFlag(7, source.isFallFlying());

            getInventory().replaceWith(source.getInventory());
            setItemInHand(InteractionHand.MAIN_HAND, source.getMainHandItem().copy());
            setItemInHand(InteractionHand.OFF_HAND, source.getOffhandItem().copy());
            for (EquipmentSlot slot : new EquipmentSlot[]{
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                setItemSlot(slot, source.getItemBySlot(slot).copy());
            }
            setAbsorptionAmount(source.getAbsorptionAmount());
            setHealth(source.getHealth());
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private record PlayerState(double x, double y, double z, float yaw, float pitch, float headYaw, float bodyYaw) {
        private static PlayerState capture(Player player) {
            return new PlayerState(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(),
                    player.getYHeadRot(), player.yBodyRot);
        }

        private void apply(FakePlayerEntity player) {
            player.setPos(x, y, z);
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.setYHeadRot(headYaw);
            player.setYBodyRot(bodyYaw);
        }
    }
}
