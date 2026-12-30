package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import studio.booger.features.commands.ArgumentSuggestions;
import studio.booger.features.commands.Command;
import studio.booger.features.modules.combat.AutoRegearModule;
import studio.booger.manager.CommandManager;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;

public class KitCommand extends Command {
    public KitCommand() {
        super("kit");
        setDescription("Create, remove, and list AutoRegear kits");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(literal("list").executes(ctx -> listKits()));
        builder.then(literal("create").then(argument("name", word())
                .executes(ctx -> createKit(getString(ctx, "name")))));
        builder.then(literal("add").then(argument("name", word())
                .executes(ctx -> createKit(getString(ctx, "name")))));
        builder.then(literal("delete").then(argument("name", word()).suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(listNames(), suggestions))
                .executes(ctx -> deleteKit(getString(ctx, "name")))));
        builder.then(literal("del").then(argument("name", word()).suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(listNames(), suggestions))
                .executes(ctx -> deleteKit(getString(ctx, "name")))));
        builder.then(literal("remove").then(argument("name", word()).suggests((ctx, suggestions) ->
                        ArgumentSuggestions.suggest(listNames(), suggestions))
                .executes(ctx -> deleteKit(getString(ctx, "name")))));
    }

    private int listKits() {
        List<String> names = listNames();
        return names.isEmpty() ? success("No kits found. Create one with {green}kit create <name>{reset}.")
                : success("Saved kits: {green}%s", String.join(", ", names));
    }

    private int createKit(String name) {
        if (mc.player == null) return fail("You must be in-game to create a kit");
        Path path = AutoRegearModule.getKitPath(name);
        if (path == null) return fail("Invalid kit name");
        try {
            Files.createDirectories(AutoRegearModule.getKitsDirectory());
            try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {

                for (int slot = 0; slot < 40; slot++) {
                    writer.write(slot + ":" + BuiltInRegistries.ITEM.getKey(
                            mc.player.getInventory().getItem(slot).getItem()));
                    writer.newLine();
                }
            }
            return success("Kit {green}%s{reset} created", name);
        } catch (Exception exception) {
            return fail("Failed to create kit %s", name);
        }
    }

    private int deleteKit(String name) {
        Path path = AutoRegearModule.getKitPath(name);
        if (path == null) return fail("Invalid kit name");
        try {
            return Files.deleteIfExists(path) ? success("Kit {green}%s{reset} removed", name)
                    : fail("Kit %s not found", name);
        } catch (Exception exception) {
            return fail("Could not remove kit %s", name);
        }
    }

    private static List<String> listNames() {
        Path directory = AutoRegearModule.getKitsDirectory();
        if (!Files.isDirectory(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().endsWith(".kit"))
                    .map(path -> path.getFileName().toString().replaceFirst("\\.kit$", ""))
                    .sorted()
                    .toList();
        } catch (Exception exception) {
            return List.of();
        }
    }
}
