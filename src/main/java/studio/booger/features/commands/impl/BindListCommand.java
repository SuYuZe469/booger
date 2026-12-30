package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.Booger;
import studio.booger.features.commands.Command;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.hud.BindListModule;
import studio.booger.manager.CommandManager;

import static studio.booger.features.commands.argument.ModuleArgumentType.module;

public class BindListCommand extends Command {

    public BindListCommand() {
        super("bindlist", "bl");
        setDescription("Toggles whether a module is hidden from the BindList HUD");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(literal("hide")
                .then(argument("module", module(true))
                        .executes(ctx -> {
                            Module targetMod = ctx.getArgument("module", Module.class);
                            if (targetMod == null) {
                                return fail("Module not found.");
                            }

                            BindListModule bindList = BindListModule.INSTANCE;
                            if (bindList == null) {
                                return fail("BindList module is not loaded.");
                            }

                            boolean nowHidden = bindList.toggleHide(targetMod.getName());

                            if (Booger.configManager != null) {
                                Booger.configManager.saveModules();
                            }

                            if (nowHidden) {
                                return success("Module {green}%s{} is now {red}hidden{} from BindList.", targetMod.getName());
                            } else {
                                return success("Module {green}%s{} is now {green}shown{} in BindList.", targetMod.getName());
                            }
                        })
                )
        );
    }
}
