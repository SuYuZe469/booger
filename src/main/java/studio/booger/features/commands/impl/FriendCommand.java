package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import studio.booger.Booger;
import studio.booger.features.commands.ArgumentSuggestions;
import studio.booger.features.modules.hud.TextRadarHudModule;
import studio.booger.features.commands.Command;
import studio.booger.features.modules.misc.FriendModule;
import studio.booger.manager.CommandManager;

import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;

public class FriendCommand extends Command {
    public FriendCommand() {
        super("friend", "friends", "f");
        setDescription("Manages your friends list");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(literal("list")
                        .executes((ctx) -> {
                            List<String> friends = Booger.friendManager.getFriends();
                            if (friends.isEmpty()) {
                                return success("You have no friends :(");
                            }
                            StringJoiner joiner = new StringJoiner(",");
                            friends.forEach(joiner::add);
                            return success("Friends (%s): %s", friends.size(), joiner);
                        }))
                .then(literal("clear")
                        .executes((ctx) -> {
                            Booger.friendManager.clearFriends();
                            return success("Cleared friends list");
                        }))
                .then(literal("save")
                        .then(argument("name", word())
                                .suggests((ctx, suggestions) -> ArgumentSuggestions.suggest(
                                        Booger.configManager.listFriendNamed(), suggestions))
                                .executes((ctx) -> {
                                    String name = getString(ctx, "name");
                                    return Booger.configManager.saveFriendNamed(name)
                                            ? success("Saved friend list as {green}%s{reset}", name)
                                            : fail("Invalid or unavailable friend list name");
                                })))
                .then(literal("load")
                        .then(argument("name", word())
                                .suggests((ctx, suggestions) -> ArgumentSuggestions.suggest(
                                        Booger.configManager.listFriendNamed(), suggestions))
                                .executes((ctx) -> {
                                    String name = getString(ctx, "name");
                                    return Booger.configManager.loadFriendNamed(name)
                                            ? success("Loaded friend list {green}%s{reset} into DefaultFriend", name)
                                            : fail("Friend list not found or invalid");
                                })))
                .then(literal("add")
                        .then(argument("username", greedyString()).suggests((ctx, suggestions) -> suggestNearbyPlayers(suggestions))
                                .executes((ctx) -> {
                                    String username = getString(ctx, "username");
                                    if (Booger.friendManager.isFriend(username)) {
                                        return success("{green} %s {reset} is already on your friends list.", username);
                                    }
                                    if (Booger.friendManager.addFriend(username)) {
                                        FriendModule.sendAddedFriendMessage(username);
                                    }
                                    return success("Added {green} %s {reset} to your friends list", username);
                                })))
                .then(literal("remove")
                        .then(argument("username", greedyString())
                                .suggests((ctx, suggestions) -> suggestNearbyPlayers(suggestions))
                                .executes((ctx) -> {
                                    String username = getString(ctx, "username");
                                    if (!Booger.friendManager.isFriend(username)) {
                                        return success("{green} %s {reset} is not on your friends list.", username);
                                    }
                                    Booger.friendManager.removeFriend(username);
                                    return success("Removed {green} %s {reset} from your friends list", username);
                                })));
    }

    private CompletableFuture<Suggestions> suggestNearbyPlayers(SuggestionsBuilder suggestions) {
        if (mc.player == null || mc.level == null) return suggestions.buildFuture();

        String remaining = suggestions.getRemainingLowerCase();

        TextRadarHudModule radar = Booger.moduleManager == null
                ? null : Booger.moduleManager.getModuleByClass(TextRadarHudModule.class);
        double range = radar == null ? 64.0 : radar.range.getValue();
        double rangeSqr = range * range;
        mc.level.players().stream()
                .filter(player -> player != mc.player)
                .filter(player -> mc.player.distanceToSqr(player) <= rangeSqr)
                .map(player -> player.getGameProfile().name())

                .filter(name -> name.toLowerCase(Locale.ROOT).contains(remaining))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(suggestions::suggest);
        return suggestions.buildFuture();
    }
}
