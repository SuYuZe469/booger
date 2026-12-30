package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.features.commands.Command;
import studio.booger.features.gui.BoogerGui;
import studio.booger.manager.CommandManager;

public class ResetGuiCommand extends Command {
    public ResetGuiCommand() {
        super("resetgui");
        setDescription("Resets the ClickGUI panel layout to the default positions");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.executes(ctx -> {
            BoogerGui.getClickGui().resetToDefaults();
            return success("ClickGUI layout reset to defaults");
        });
    }
}
