package studio.booger.features.modules.combat.CrystalAura;

import studio.booger.features.modules.combat.AutoCrystal.AutoCrystalDamage;
import studio.booger.features.modules.combat.CrystalAuraModule;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

public class CrystalCalcManager {
    private final CrystalAuraModule module;
    private final List<CrystalData<?>> results = new CopyOnWriteArrayList<>();
    private boolean isCalculating = false;

    public CrystalCalcManager(CrystalAuraModule module) {
        this.module = module;
    }

    public void runCalc() {
        if (isCalculating) return;
        isCalculating = true;

        List<Player> targets = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            isCalculating = false;
            return;
        }

        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive()) continue;
            if (mc.player.distanceToSqr(player) <= module.targetRange.getValue() * module.targetRange.getValue()) {
                targets.add(player);
            }
        }

        if (targets.isEmpty()) {
            results.clear();
            isCalculating = false;
            return;
        }

        CompletableFuture.runAsync(() -> {
            List<CrystalData<?>> tempResults = new ArrayList<>();

            for (Entity entity : mc.level.getEntitiesOfClass(EndCrystal.class, mc.player.getBoundingBox().inflate(module.breakRange.getValue()), Entity::isAlive)) {
                if (module.optimizer.isDead(entity.getId())) continue;

                float selfDamage = AutoCrystalDamage.calculateEntity(mc.level, mc.player, entity.position(), Set.of(), false);
                if (selfDamage > module.maxSelfDamage.getValue()) continue;

                for (Player target : targets) {
                    float damage = AutoCrystalDamage.calculateEntity(mc.level, target, entity.position(), Set.of(), false);
                    if (damage >= module.minDamage.getValue()) {
                        tempResults.add(new CrystalData<>(entity, entity.position(), target, damage, selfDamage));
                    }
                }
            }

            BlockPos playerPos = mc.player.blockPosition();
            int radius = (int) Math.ceil(module.placeRange.getValue());
            for (int x = -radius; x <= radius; x++) {
                for (int y = -radius; y <= radius; y++) {
                    for (int z = -radius; z <= radius; z++) {
                        BlockPos pos = playerPos.offset(x, y, z);
                        if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > module.placeRange.getValue() * module.placeRange.getValue()) continue;

                        if (!module.canUseOnBlock(pos)) continue;

                        Vec3 crystalVec = new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                        float selfDamage = AutoCrystalDamage.calculateEntity(mc.level, mc.player, crystalVec, Set.of(), false);
                        if (selfDamage > module.maxSelfDamage.getValue()) continue;

                        for (Player target : targets) {
                            float damage = AutoCrystalDamage.calculateEntity(mc.level, target, crystalVec, Set.of(), false);
                            if (damage >= module.minDamage.getValue()) {
                                tempResults.add(new CrystalData<>(pos, crystalVec, target, damage, selfDamage));
                            }
                        }
                    }
                }
            }

            results.clear();
            results.addAll(tempResults);
            isCalculating = false;
        });
    }

    public List<CrystalData<Entity>> getEntityResults() {
        List<CrystalData<Entity>> list = new ArrayList<>();
        for (CrystalData<?> data : results) {
            if (data.getValue() instanceof Entity) {
                list.add((CrystalData<Entity>) data);
            }
        }
        return list;
    }

    public List<CrystalData<BlockPos>> getBaseResults() {
        List<CrystalData<BlockPos>> list = new ArrayList<>();
        for (CrystalData<?> data : results) {
            if (data.getValue() instanceof BlockPos) {
                list.add((CrystalData<BlockPos>) data);
            }
        }
        return list;
    }

    public List<CrystalData<BlockPos>> getBasePlacements() {
        List<CrystalData<BlockPos>> list = new ArrayList<>();
        for (CrystalData<BlockPos> data : getBaseResults()) {
            if (module.canUseOnBlock(data.getValue())) {
                list.add(data);
            }
        }
        return list;
    }
}
