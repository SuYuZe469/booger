package studio.booger.features.modules.misc;

import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;

public class NoSoundModule extends Module {
    public static NoSoundModule INSTANCE;

    public final Setting<Boolean> swing = bool("Swing", true);
    public final Setting<Boolean> explode = bool("Explode", false);
    public final Setting<Boolean> armor = bool("Armor", false);

    public NoSoundModule() {
        super("NoSound", "Mutes specific annoying game sounds.", Category.MISC);
        INSTANCE = this;
    }

    public static boolean shouldMute(String soundPath) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || soundPath == null) {
            return false;
        }
        if (INSTANCE.swing.getValue()) {
            if (soundPath.contains("attack") || soundPath.contains("player.attack")) {
                return true;
            }
        }
        if (INSTANCE.explode.getValue()) {
            if (soundPath.contains("explode") || soundPath.contains("explosion")) {
                return true;
            }
        }
        if (INSTANCE.armor.getValue()) {
            if (soundPath.contains("armor.equip") || soundPath.contains("item.armor.equip")) {
                return true;
            }
        }

        return false;
    }
}
