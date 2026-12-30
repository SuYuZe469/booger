package studio.booger.features.commands.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import studio.booger.Booger;
import studio.booger.features.commands.Command;
import studio.booger.features.modules.hud.TextRadarHudModule;
import studio.booger.manager.CommandManager;

import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;

public class YegouCommand extends Command {
    public YegouCommand() {
        super("yegou");
        setDescription("Manage the yegou (wild dog) list.");
    }

    @Override
    public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
        builder.then(literal("list")
                        .executes((ctx) -> {
                            List<String> list = Booger.yegouManager.getYegou();
                            if (list.isEmpty()) {
                                return success("野狗名单为空.");
                            }
                            StringJoiner joiner = new StringJoiner(", ");
                            list.forEach(joiner::add);
                            return success("野狗名单 (%s): %s", list.size(), joiner);
                        }))
                .then(literal("announce")
                        .executes((ctx) -> {
                            if (mc.player == null || mc.getConnection() == null) return fail("无法发送.");
                            List<String> list = Booger.yegouManager.getYegou();
                            String message;
                            if (list.isEmpty()) {
                                message = "!!!当前野狗名单: (空)";
                            } else {
                                StringJoiner joiner = new StringJoiner(", ");
                                list.forEach(joiner::add);
                                message = "!!!当前野狗名单: " + joiner;
                            }
                            mc.getConnection().sendChat(message + " " + randomLetters());
                            return success();
                        }))
                .then(literal("add")
                        .then(argument("username", greedyString())
                                .suggests((ctx, suggestions) -> suggestNearbyPlayers(suggestions))
                                .executes((ctx) -> {
                                    String username = getString(ctx, "username");
                                    if (Booger.yegouManager.isYegou(username)) {
                                        return success("{green}%s{reset} 已在野狗名单中.", username);
                                    }
                                    if (Booger.yegouManager.addYegou(username)) {
                                        if (mc.getConnection() != null) {

                                            String command = "msg " + username + " 你因为无脑狗叫已被判定为野狗戴上狗链进入野狗名单 " + randomLetters();
                                            mc.getConnection().sendCommand(command);
                                        }
                                    }
                                    return success("已将 {green}%s{reset} 加入野狗名单", username);
                                })))
                .then(literal("remove")
                        .then(argument("username", greedyString())
                                .suggests((ctx, suggestions) -> suggestNearbyPlayers(suggestions))
                                .executes((ctx) -> {
                                    String username = getString(ctx, "username");
                                    if (!Booger.yegouManager.isYegou(username)) {
                                        return success("{green}%s{reset} 不在野狗名单中.", username);
                                    }
                                    if (Booger.yegouManager.isBuiltin(username)) {
                                        return fail("{red}%s{reset} 是内置野狗, 不可删除.", username);
                                    }
                                    Booger.yegouManager.removeYegou(username);
                                    if (mc.getConnection() != null) {

                                        String command = "msg " + username + " 你已被取下狗链脱离野狗名单 " + randomLetters();
                                        mc.getConnection().sendCommand(command);
                                    }
                                    return success("已将 {green}%s{reset} 移出野狗名单", username);
                                })));
    }
    private static String randomLetters() {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        return sb.toString();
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
