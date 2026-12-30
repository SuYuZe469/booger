package studio.booger.features.modules.combat.AutoCrystal.prediction;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class PredictionPlayer extends RemotePlayer {

    private final Player source;

    PredictionPlayer(ClientLevel level, GameProfile profile, Player source) {
        super(level, profile);
        this.source = source;
    }

    static PredictionPlayer create(Player source) {
        if (!(source != null && source.level() instanceof ClientLevel level)) return null;
        PredictionPlayer prediction = new PredictionPlayer(level, source.getGameProfile(), source);
        prediction.copyStateFrom(source);
        return prediction;
    }

    void copyStateFrom(Player source) {
        copyPosition(source);
        setPose(source.getPose());
        setYHeadRot(source.getYHeadRot());
        setYBodyRot(source.yBodyRot);
        setOnGround(source.onGround());
        setShiftKeyDown(source.isShiftKeyDown());
        setSprinting(source.isSprinting());
        setSwimming(source.isSwimming());
        setNoGravity(source.isNoGravity());
        setDeltaMovement(source.getDeltaMovement());
        getAbilities().flying = source.getAbilities().flying;
        getAbilities().mayfly = source.getAbilities().mayfly;
        getAbilities().instabuild = source.getAbilities().instabuild;
        getAbilities().invulnerable = source.getAbilities().invulnerable;
    }

    void copyStateFrom(PredictionPlayer source) {
        copyPosition(source);
        setPose(source.getPose());
        setYHeadRot(source.getYHeadRot());
        setYBodyRot(source.yBodyRot);
        setOnGround(source.onGround());
        setShiftKeyDown(source.isShiftKeyDown());
        setSprinting(source.isSprinting());
        setSwimming(source.isSwimming());
        setNoGravity(source.isNoGravity());
        setDeltaMovement(source.getDeltaMovement());
        getAbilities().flying = source.getAbilities().flying;
        getAbilities().mayfly = source.getAbilities().mayfly;
        getAbilities().instabuild = source.getAbilities().instabuild;
        getAbilities().invulnerable = source.getAbilities().invulnerable;
    }

    void moveTo(Vec3 position) {
        setPos(position);
    }

    void syncPose(Player source) {
        if (getPose() != source.getPose()) {
            setPose(source.getPose());
            refreshDimensions();
        }
    }

    void travelWithInput(Vec3 input) {
        travel(input);
    }

    void moveOneTick(Vec3 velocity) {
        move(MoverType.SELF, velocity);
        clearMovementThisTick();
    }

    @Override
    protected boolean isLocalClientAuthoritative() {
        return true;
    }

    @Override
    public boolean canSimulateMovement() {
        return true;
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE;
    }

    @Override
    public float getSpeed() {
        return source == null ? super.getSpeed() : (float) source.getAttributeValue(Attributes.MOVEMENT_SPEED);
    }

    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        return source == null ? super.getAttributeValue(attribute) : source.getAttributeValue(attribute);
    }

    @Override
    public int getArmorValue() {
        return source == null ? super.getArmorValue() : source.getArmorValue();
    }

    @Override
    public MobEffectInstance getEffect(Holder<MobEffect> effect) {
        return source == null ? super.getEffect(effect) : source.getEffect(effect);
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return source == null ? super.getItemBySlot(slot) : source.getItemBySlot(slot);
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
