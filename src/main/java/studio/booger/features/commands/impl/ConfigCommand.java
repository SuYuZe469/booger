package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.Booger;
import studio.booger.features.commands.ArgumentSuggestions;
import studio.booger.features.commands.Command;
import studio.booger.manager.CommandManager;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;

public class ConfigCommand extends Command {
    public ConfigCommand() {
        super("config", "cfg");
        setDescription("Save, load, clear, delete, and list module configurations");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(literal("save").then(argument("name", word())
                .suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(Booger.configManager.listNamed(), suggestions))
                .executes(ctx -> Booger.configManager.saveNamed(getString(ctx, "name"))
                        ? success("Saved config {green}%s", getString(ctx, "name"))
                        : fail("Invalid or unavailable config name"))));
        builder.then(literal("load").then(argument("name", word())
                .suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(Booger.configManager.listNamed(), suggestions))
                .executes(ctx -> Booger.configManager.loadNamed(getString(ctx, "name"))
                        ? success("Loaded config {green}%s", getString(ctx, "name"))
                        : fail("Config not found or invalid"))));
        builder.then(literal("del").then(argument("name", word())
                .suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(Booger.configManager.listNamed(), suggestions))
                .executes(ctx -> Booger.configManager.deleteNamed(getString(ctx, "name"))
                        ? success("Deleted config {green}%s", getString(ctx, "name"))
                        : fail("Config not found or could not be deleted"))));
        builder.then(literal("delete").then(argument("name", word())
                .suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(Booger.configManager.listNamed(), suggestions))
                .executes(ctx -> Booger.configManager.deleteNamed(getString(ctx, "name"))
                        ? success("Deleted config {green}%s", getString(ctx, "name"))
                        : fail("Config not found or could not be deleted"))));
        builder.then(literal("list").executes(ctx -> {
            var names = Booger.configManager.listNamed();
            if (names.isEmpty()) return success("No saved configs");
            return success("Configs: {green}%s", String.join(", ", names));
        }));
        builder.then(literal("clear").executes(ctx -> Booger.configManager.clearLiveConfig()
                ? success("Cleared current config: all modules disabled and reset to defaults. Saved configs are untouched")
                : fail("Failed to clear config")));
        builder.then(literal("folder").executes(ctx -> {
            Path path = FabricLoader.getInstance().getGameDir().resolve("booger");
            try {
                Runtime.getRuntime().exec(new String[]{"explorer", path.toAbsolutePath().toString()});
            } catch (Exception e) {
                return fail("无法打开配置文件夹");
            }
            return success("已打开配置文件夹");
        }));
    }
}
