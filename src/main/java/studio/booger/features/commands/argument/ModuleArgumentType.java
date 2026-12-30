package studio.booger.features.commands.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import studio.booger.Booger;
import studio.booger.features.Feature;
import studio.booger.features.commands.CommandExceptions;
import studio.booger.features.modules.Module;

import java.util.concurrent.CompletableFuture;

import static studio.booger.features.commands.ArgumentSuggestions.suggest;

public record ModuleArgumentType(boolean fullName) implements ArgumentType<Module> {
    @Override
    public Module parse(StringReader reader) throws CommandSyntaxException {
        String value = reader.readString().toLowerCase();

        for (Module module : Booger.moduleManager.getModules()) {
            if (value.equalsIgnoreCase(module.getName()) || module.getName().startsWith(value)) {
                return module;
            }
        }

        throw CommandExceptions.invalidArgument("Invalid module").createWithContext(reader);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        return suggest(Booger.moduleManager.getModules(), Feature::getName, builder);
    }

    public static ModuleArgumentType module() {
        return module(false);
    }

    public static ModuleArgumentType module(boolean fullName) {
        return new ModuleArgumentType(fullName);
    }

    public static Module getModule(CommandContext<?> ctx, String name) {
        return ctx.getArgument(name, Module.class);
    }
}
