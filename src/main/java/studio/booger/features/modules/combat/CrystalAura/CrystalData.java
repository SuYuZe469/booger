package studio.booger.features.modules.combat.CrystalAura;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class CrystalData<T> {
    private T value;
    private Vec3 crystalVec;
    private LivingEntity target;
    private double damageToTarget;
    private double damageToPlayer;
    private final long startTime = System.currentTimeMillis();
    private boolean active = true;

    public CrystalData(T value, Vec3 crystalVec, LivingEntity target, double damageToTarget, double damageToPlayer) {
        this.value = value;
        this.crystalVec = crystalVec;
        this.target = target;
        this.damageToTarget = damageToTarget;
        this.damageToPlayer = damageToPlayer;
    }

    public T getValue() { return value; }
    public Vec3 getCrystalVec() { return crystalVec; }
    public LivingEntity getTarget() { return target; }
    public double getDamageToTarget() { return damageToTarget; }
    public double getDamageToPlayer() { return damageToPlayer; }

    public long getStartTime() { return startTime; }
    public boolean isActive() { return active; }
    public void setInactive() { this.active = false; }

    public void setDamageToTarget(double damageToTarget) { this.damageToTarget = damageToTarget; }
    public void setDamageToPlayer(double damageToPlayer) { this.damageToPlayer = damageToPlayer; }

    public static class Immediate<T> extends CrystalData<T> {
        private final String tag;

        public Immediate(String tag, T value, Vec3 crystalVec, LivingEntity target, float damageToTarget, float damageToPlayer) {
            super(value, crystalVec, target, damageToTarget, damageToPlayer);
            this.tag = tag;
        }

        public String getTag() { return tag; }
    }
}
