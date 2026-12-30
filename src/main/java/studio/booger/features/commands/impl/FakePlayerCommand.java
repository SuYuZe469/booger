package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.Booger;
import studio.booger.features.commands.Command;
import studio.booger.features.modules.misc.FakePlayerModule;
import studio.booger.manager.CommandManager;

public final class FakePlayerCommand extends Command {
    public FakePlayerCommand() {
        super("fakeplayer");
        setDescription("Toggles FakePlayer or its movement recording and playback");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.executes(context -> toggleModule());
        builder.then(literal("record").executes(context -> toggleRecord()));
        builder.then(literal("play").executes(context -> togglePlay()));
    }

    private int toggleModule() {
        FakePlayerModule module = module();
        if (module == null) return fail("FakePlayer is not initialized");

        module.toggle();
        return success("FakePlayer is now %s", module.isEnabled() ? "{green}enabled" : "{red}disabled");
    }

    private int toggleRecord() {
        FakePlayerModule module = module();
        if (module == null) return fail("FakePlayer is not initialized");

        boolean enabled = !module.record.getValue();
        module.record.setValue(enabled);
        return success("FakePlayer recording is now %s", enabled ? "{green}enabled" : "{red}disabled");
    }

    private int togglePlay() {
        FakePlayerModule module = module();
        if (module == null) return fail("FakePlayer is not initialized");

        boolean enabled = !module.play.getValue();
        module.play.setValue(enabled);
        return success("FakePlayer playback is now %s", enabled ? "{green}enabled" : "{red}disabled");
    }

    private static FakePlayerModule module() {
        return Booger.moduleManager == null ? null : Booger.moduleManager.getModuleByClass(FakePlayerModule.class);
    }
}
