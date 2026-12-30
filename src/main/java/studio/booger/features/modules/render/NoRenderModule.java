package studio.booger.features.modules.render;

import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffects;

public class NoRenderModule extends Module {
    private static NoRenderModule INSTANCE;

    public final Setting<Boolean> potionsIcon = bool("PotionsIcon", true);
    public final Setting<Boolean> portal = bool("Portal", true);
    public final Setting<Boolean> nausea = bool("Nausea", true);
    public final Setting<Boolean> guiToast = bool("GuiToast", false);
    public final Setting<Boolean> fireOverlay = bool("FireOverlay", true);
    public final Setting<Boolean> waterOverlay = bool("WaterOverlay", true);
    public final Setting<Boolean> blockOverlay = bool("BlockOverlay", true);
    public final Setting<Boolean> hurtCam = bool("HurtCam", true);
    public final Setting<Boolean> totem = bool("Totem", true);
    public final Setting<Boolean> weather = bool("Weather", false);
    public final Setting<Boolean> darkness = bool("Darkness", true);
    public final Setting<Boolean> fog = bool("Fog", false);
    public final Setting<Boolean> blindness = bool("Blindness", true);
    public final Setting<Boolean> entityFire = bool("EntityFire", true);
    public final Setting<Boolean> invisible = bool("Invisible", false);
    public final Setting<Boolean> potions = bool("Potions", true);
    public final Setting<Boolean> xp = bool("XP", true);
    public final Setting<Boolean> arrows = bool("Arrows", false);
    public final Setting<Boolean> eggs = bool("Eggs", false);
    public final Setting<Boolean> items = bool("Items", false);
    public final Setting<Boolean> armorParts = bool("ArmorParts", true);
    public final Setting<Boolean> armorTrim = bool("ArmorTrim", true);
    public final Setting<Boolean> armorGlint = bool("ArmorGlint", true);
    public final Setting<Boolean> witherHearts = bool("WitherHearts", true);
    public final Setting<Boolean> effect = bool("Effect", true);
    public final Setting<Boolean> guardian = bool("Guardian", true);
    public final Setting<Boolean> explosions = bool("Explosions", true);
    public final Setting<Boolean> campFire = bool("CampFire", false);
    public final Setting<Boolean> fireworks = bool("Fireworks", true);
    public final Setting<Boolean> title = bool("Title", false);
    public final Setting<Boolean> bossBar = bool("BossBar", true);

    public final Setting<Boolean> containerBackground = bool("ContainerBg", true,
            "Disables dark background gradient when viewing inventory and containers.");
    public final Setting<Boolean> pauseBackground = bool("PauseMenuBg", false,
            "Disables dark background mask and texture in ESC pause menu.");

    public NoRenderModule() {
        super("NoRender", "Disables overlays, particles and entity visuals.", Category.RENDER);
        INSTANCE = this;
    }

    public static NoRenderModule getInstance() {
        return INSTANCE;
    }

    public static boolean isActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static boolean option(Setting<Boolean> option) {
        return isActive() && option.getValue();
    }

    public static boolean noContainerBackground() {
        return INSTANCE != null && option(INSTANCE.containerBackground);
    }

    public static boolean noPauseBackground() {
        return INSTANCE != null && option(INSTANCE.pauseBackground);
    }

    @Subscribe
    public void onTick(TickEvent.Pre event) {
        if (nullCheck()) return;
        if (option(darkness) && mc.player.hasEffect(MobEffects.DARKNESS)) {
            mc.player.removeEffectNoUpdate(MobEffects.DARKNESS);
        }
    }

    @Subscribe
    public void onPacketReceive(PacketEvent.Receive event) {
        if (option(title)) {
            if (event.getPacket() instanceof ClientboundSetTitleTextPacket
                    || event.getPacket() instanceof ClientboundSetTitlesAnimationPacket
                    || event.getPacket() instanceof ClientboundClearTitlesPacket) {
                event.cancel();
                return;
            }
        }
        if (option(darkness) && event.getPacket() instanceof ClientboundUpdateMobEffectPacket packet) {
            if (mc.player != null && packet.getEntityId() == mc.player.getId()) {
                if (packet.getEffect().equals(MobEffects.DARKNESS)) {
                    event.cancel();
                }
            }
        }
    }
}
