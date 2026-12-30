package studio.booger.features.modules.render;

import studio.booger.Booger;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

import java.awt.Color;

public class ShaderModule extends Module {
    private static ShaderModule INSTANCE;

    public final Setting<Boolean> self = bool("Self", true);
    public final Setting<Boolean> crystals = bool("Crystals", true);
    public final Setting<Boolean> animals = bool("Animals", false);
    public final Setting<Boolean> hostiles = bool("Hostiles", false);
    public final Setting<Boolean> thrown = bool("Thrown", true);
    public final Setting<Boolean> hands = bool("Hands", true);
    public final Setting<Boolean> items = bool("Items", false);
    public final Setting<Boolean> invisible = bool("Invisible", false);
    public final Setting<Boolean> players = bool("Players", true);

    public final Setting<ShaderMode> shader = mode("Shader", ShaderMode.COLOR);
    public final Setting<Color> color = color("Color", 222, 191, 222, 0);
    public final Setting<Color> color2 = color("Color2", 255, 0, 255, 100);
    public final Setting<Color> outline = color("Outline", 106, 197, 222, 255);
    public final Setting<Color> outline2 = color("Outline2", 255, 0, 255, 255);
    public final Setting<OutlineType> outlineType = mode("OutlineType", OutlineType.MULTILAYER);
    public final Setting<Integer> lineWidth = num("OutlineWidth", 10, 0, 50);
    public final Setting<Integer> speed = num("Speed", 2, 1, 100);
    public final Setting<Float> fractal = num("Fractal", 2.5f, 0.0f, 10.0f);
    public final Setting<Float> factor = num("Factor", 2.0f, 0.0f, 20.0f);
    public final Setting<Integer> count = num("Count", 8, 0, 20);
    public final Setting<Float> steps = num("Steps", 60.0f, 5.0f, 100.0f);
    public final Setting<Boolean> ranged = bool("Range", true);
    public final Setting<Double> range = num("RangeValue", 83.8, 0.1, 300.0);

    public ShaderModule() {
        super("Shader", "Earthhack entity shader effects", Category.RENDER);
        color2.setVisibility(value -> shader.getValue() == ShaderMode.CIRCLE);
        outline2.setVisibility(value -> shader.getValue() == ShaderMode.CIRCLE);
        fractal.setVisibility(value -> shader.getValue() == ShaderMode.GRADIENT);
        factor.setVisibility(value -> shader.getValue() == ShaderMode.GRADIENT);
        count.setVisibility(value -> shader.getValue() == ShaderMode.LINES);
        steps.setVisibility(value -> shader.getValue() == ShaderMode.CIRCLE);
        range.setVisibility(value -> ranged.getValue());
        INSTANCE = this;
    }

    @Override
    public void onDisable() {
        if (Booger.shaderManager != null) {
            Booger.shaderManager.reload();
        }
    }

    public boolean apply(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.isInvisible() && !invisible.getValue()) {
            return false;
        }
        if (ranged.getValue() && mc.player != null && mc.player.distanceToSqr(entity) > range.getValue() * range.getValue()) {
            return false;
        }
        if (entity instanceof Player && !players.getValue()) {
            return false;
        }
        if (entity instanceof LocalPlayer && !self.getValue()) {
            return false;
        }
        if (entity instanceof EndCrystal && !crystals.getValue()) {
            return false;
        }
        if (entity instanceof Animal && !animals.getValue()) {
            return false;
        }
        if (entity instanceof Monster && !hostiles.getValue()) {
            return false;
        }
        if (entity instanceof ThrowableProjectile && !thrown.getValue()) {
            return false;
        }
        return !(entity instanceof ItemEntity) || items.getValue();
    }

    public Color createFill() {
        return color.getValue();
    }

    public Color createFill2() {
        return color2.getValue();
    }

    public Color createOutline() {
        return outline.getValue();
    }

    public Color createOutline2() {
        return outline2.getValue();
    }

    public float getAlpha() {
        return color.getValue().getAlpha() / 255.0f;
    }

    public float getOutlineAlpha() {
        return outline.getValue().getAlpha() / 255.0f;
    }

    public static ShaderModule getInstance() {
        return INSTANCE;
    }

    public static boolean isActive() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public enum ShaderMode {
        COLOR,
        GRADIENT,
        TRUCHET,
        LINES,
        FLOWERS,
        SOUP,
        FLUID,
        CIRCLE,
        NEON,
        TEXTURE,
        SMOOTH
    }

    public enum OutlineType {
        SOLID,
        GLOW,
        OVERLAY,
        MULTILAYER
    }
}
