package studio.booger.features.modules.combat.CrystalAura;

import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;

public class CrystalOptimizer {
    private final Set<Integer> deadCrystals = new ConcurrentSkipListSet<>();

    public boolean isDead(int id) {
        return deadCrystals.contains(id);
    }

    public void setDead(int id) {
        deadCrystals.add(id);
    }

    public void clear() {
        deadCrystals.clear();
    }
}
