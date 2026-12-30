package studio.booger.features.modules.misc;

import studio.booger.event.system.Subscribe;
import studio.booger.Booger;
import studio.booger.event.impl.entity.DeathEvent;
import studio.booger.event.impl.entity.TotemEvent;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class AutoEZModule extends Module {

    public enum TauntMode {
        CUSTOM, COUNT, CATGIRL,
        GENTLEMAN, CLASSICAL, REPORT, SYSTEM, OFFICE, REVIEW,
        NSFW,

        RANDOM
    }

    public enum SendMode {PUBLIC, PRIVATE}

    private static final List<String> COUNT_LADDER = List.of(
            "一破！卧龙出山",
            "二连！举世无双",
            "三杀！三阳开泰",
            "四杀！四方无敌",
            "五杀！五方俱灭",
            "六杀！六道轮回"
    );

    private static final List<String> CATGIRL = List.of(
            "喵呜～%player% 被本喵拍扁啦，%totems% 个图腾都不够垫爪子的呢～",
            "哼哼，%player% 你的图腾好好吃喵！一共 %totems% 个，谢谢款待～",
            "%player% 你也太不禁逗了吧喵～才 %totems% 个图腾就躺下了？",
            "本喵的爪子可是很利的哦～%player%，下次记得多带几个图腾喵！",
            "喵？%player% 怎么不动了？人家还没玩够呢～（%totems% 个图腾）",
            "呐呐～%player%，你的 %totems% 个图腾现在都是本喵的战利品咯♪",
            "坏猫猫要开始咬人啦喵！%player% 已被咬掉 %totems% 个图腾～",
            "%player% 乖乖躺好喵～本喵今天心情好，就收下这 %totems% 个图腾吧",
            "唔姆～%player% 的味道一般般嘛，%totems% 个图腾都嚼不出味道喵",
            "喵哈哈～%player% 又送来 %totems% 个图腾，本喵的收藏又变多啦！",
            "%player% 你抖什么呀～本喵的爪子还没伸出来呢喵",
            "咕噜咕噜～吃饱了喵。%player% 的 %totems% 个图腾正好当点心",
            "笨蛋 %player%，图腾要这样用的啦——啊，你已经没有了喵",
            "本喵勉为其难地收下 %player% 的 %totems% 个图腾，不许再送了哦～",
            "喵～%player% 下次再来陪本喵玩嘛，记得多带点图腾♪"
    );

    private static final List<String> GENTLEMAN = List.of(
            "承让了，%player%。",
            "%player% 兄台好身手，可惜差了 %totems% 个图腾的运气。",
            "多谢 %player% 的 %totems% 个图腾，笑纳了。",
            "承蒙 %player% relent，在下侥幸。",
            "%player% 走好，不送。",
            "此番切磋，%player% 受累了。",
            "在下唐突，%player% 的 %totems% 个图腾权当见面礼。",
            "%player% 技艺不俗，来日再会。",
            "得罪了，%player%，非战之罪。",
            "%player% 请起，地上凉。",
            "承 %player% 相让 %totems% 个图腾，愧不敢当。",
            "%player% 不必挂怀，胜负乃兵家常事。",
            "在下先行一步，%player% 慢慢来。",
            "%player% 的图腾成色不错，可惜只有 %totems% 个。",
            "多有冒犯，%player%，改日必当奉还。"
    );

    private static final List<String> CLASSICAL = List.of(
            "%player% 者，今已伏诛。",
            "昔有 %player%，持图腾 %totems% 枚，终未免于难。",
            "一战功成，%player% 归于尘土。",
            "%player% 虽勇，奈何天不假年。",
            "剑锋所指，%player% 应声而倒。",
            "%player% 空有 %totems% 枚图腾，未能续命半刻。",
            "兵败如山倒，%player% 是也。",
            "%player% 之名，自此不复见于此地。",
            "胜负已分，%player% 无须多言。",
            "%player% 力竭，图腾 %totems% 枚尽付东流。",
            "天时地利皆不在 %player%，惜哉。",
            "%player% 殁，无人收尸。",
            "此役 %player% 折损图腾 %totems% 枚，可谓惨烈。",
            "%player% 已矣，来者犹可追。",
            "螳臂当车，%player% 不自量也。"
    );

    private static final List<String> REPORT = List.of(
            "【战报】%player% 阵亡，消耗图腾 %totems% 枚。",
            "目标 %player% 已清除。",
            "%player% 退场。图腾统计：%totems%。",
            "【实况】%player% 于交战中失去战斗能力。",
            "本场 %player% 累计消耗图腾 %totems% 个，仍未能扭转局势。",
            "%player% 出局，战场态势无变化。",
            "【通报】%player% 已确认阵亡。",
            "%player% 的防线宣告崩溃，图腾余量归零。",
            "交战结束。%player%：败。",
            "%player% 在 %totems% 次续命后停止抵抗。",
            "【数据】%player% 存活时长不足以完成统计。",
            "%player% 已从战场移除。",
            "本次交战 %player% 未取得有效反击。",
            "%player% 阵亡，图腾消耗 %totems%，无后续。",
            "战场清点完毕，%player% 不在列。"
    );

    private static final List<String> SYSTEM = List.of(
            "[SYSTEM] Target %player% eliminated. Totems: %totems%.",
            "[INFO] %player% has been removed from the session.",
            "[WARN] %player% 的连接质量不足以支撑本次战斗。",
            "[ERROR] %player% stopped responding after %totems% totem(s).",
            "[SYSTEM] Cleanup complete. Subject: %player%.",
            "[DEBUG] %player%.health = 0; totems_consumed = %totems%;",
            "[INFO] 已回收 %player% 的 %totems% 个图腾资源。",
            "[FATAL] %player% terminated unexpectedly.",
            "[SYSTEM] 进程 %player% 已被终止，退出码 %totems%。",
            "[TRACE] %player% -> void",
            "[WARN] %player% 尝试续命 %totems% 次，全部失败。",
            "[SYSTEM] Session closed for %player%.",
            "[INFO] %player% 已移出活动列表。",
            "[ERROR] Unable to revive %player%: totem pool exhausted (%totems%).",
            "[SYSTEM] %player% offline."
    );

    private static final List<String> OFFICE = List.of(
            "%player% 的绩效考核未通过，已办理离职手续（消耗图腾 %totems% 个）。",
            "恭喜 %player% 喜提毕业，HR 已收回 %totems% 个图腾。",
            "%player% 同学，你的试用期到此结束。",
            "%player% 未达成本季度 KPI，已优化。",
            "关于 %player% 的调岗通知：即日起转入地面部门。",
            "%player% 连续 %totems% 次申请加班续命，均未获批。",
            "感谢 %player% 为团队做出的 %totems% 个图腾的贡献。",
            "%player% 的工位已清空，请勿再刷卡。",
            "根据末位淘汰制，%player% 本轮出局。",
            "%player% 的项目宣告失败，复盘会取消。",
            "%player%，你的 %totems% 个图腾预算已全部超支。",
            "%player% 已完成交接，祝前程似锦。",
            "内部通知：%player% 因不可抗力停止服务。",
            "%player% 的转正申请被驳回，理由：血量不足。",
            "%player% 已列入不再合作名单。"
    );

    private static final List<String> REVIEW = List.of(
            "复盘：%player% 在 %totems% 个图腾后失守，建议加强补给节奏。",
            "%player% 的问题在于起手位置，和 %totems% 个图腾无关。",
            "建议 %player% 下次注意开局的站位选择。",
            "%player% 本局的图腾使用效率偏低（%totems% 个）。",
            "从数据看，%player% 的失误集中在中段。",
            "%player%，你的问题不是操作，是决策。",
            "小结：%player% 在劣势下未及时脱离，导致 %totems% 个图腾全部浪费。",
            "%player% 需要加练的是撤退时机，不是对拼。",
            "客观讲，%player% 打得不算差，只是差得比较全面。",
            "%player% 的 %totems% 个图腾如果分配得当，或许能多撑三秒。",
            "建议 %player% 回放一下刚才那一段。",
            "%player% 的问题在于把图腾当成了续命而不是资源。",
            "本局 %player% 暴露出的短板比较明显，建议逐项改进。",
            "%player%，多打几把就好了，真的。",
            "总结：%player% 输在了准备阶段，%totems% 个图腾只是结果。"
    );

    private static final List<String> NSFW = List.of(
            "%player% 我这里水多.你要过来玩吗?",
            "%player% 长得吓人和长的吓人可不是一回事。",
            "主人 %player% 把月亮塞进人家后面，然后喷出今晚的银河。",
            "%player% 金主大人出手真阔，喵都记在小本本上了!!",
            "%player% 我耐草皮鼓翘，主人一顶我就叫。",
            "%player% 我这里又湿又软，你真的不摸摸吗？",
            "主人 %player% 今晚把星星一颗颗塞进来，人家慢慢喷给你看。",
            "%player% 金主大人出手太大方，喵都想直接坐上去了。",
            "%player% 金主大人给喵打赏，喵的心和下面一起湿。",
            "%player% 我这里又热又滑，你真的不试一下吗？",
            "%player% 金主大人今天打赏得太狠，喵都有点站不稳了。",
            "%player% 长得吓人是你的本事，被吓到是我的问题。",
            "%player% 长得吓人是你的武器，被吓到是我的奖励。",
            "%player% 金主出手一次，喵就记住一辈子。",
            "%player% 姐姐已经水漫金山，弟弟却还在垂头丧气。",
            "%player% 金主大人又打赏了，喵今晚一定把你吃干抹净。",
            "%player% 金主大人出手真阔，喵都记在小本本上了!!",
            "%player% 金主大人又给喵打了钱，喵今晚一定好好报答!!",
            "%player% 金主大人给咱喵打了20w!!"

    );

    private static final Map<TauntMode, List<String>> POOLS = Map.of(
            TauntMode.CATGIRL, CATGIRL,
            TauntMode.GENTLEMAN, GENTLEMAN,
            TauntMode.CLASSICAL, CLASSICAL,
            TauntMode.REPORT, REPORT,
            TauntMode.SYSTEM, SYSTEM,
            TauntMode.OFFICE, OFFICE,
            TauntMode.REVIEW, REVIEW,
            TauntMode.NSFW, NSFW
    );

    private static final List<String> ALL_POOLED =
            POOLS.values().stream().flatMap(List::stream).toList();

    public final Setting<TauntMode> mode = mode("Mode", TauntMode.REPORT);

    public final Setting<String> custom = str("Message", "Ezzzz %player% ！");
    public final Setting<SendMode> sendMode = mode("SendMode", SendMode.PUBLIC);

    public final Setting<Long> sendDelay = num("SendDelay", 1200L, 1000L, 5000L, 50L);

    public final Setting<Long> targetCooldown = num("TargetCooldown", 3000L, 0L, 30000L, 100L);
    public final Setting<Boolean> ignoreFriends = bool("IgnoreFriends", true);
    public final Setting<Double> range = num("Range", 20.0, 0.0, 128.0, 1.0);

    public final Setting<Long> streakTimeout = num("StreakTimeout", 15000L, 1000L, 120000L, 500L);
    public final Setting<Boolean> antiSpam = bool("AntiSpam", false,
            "Appends 4 random English letters to each AutoEZ message.");

    private final Map<UUID, Integer> totems = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastAnnounced = new ConcurrentHashMap<>();
    private final Queue<String> outbox = new ArrayDeque<>();

    private long lastSentMs;
    private int streak;
    private long lastKillMs;

    public AutoEZModule() {
        super("AutoEZ", "Announces kills in chat.", Category.MISC);
        custom.setVisibility(value -> mode.getValue() == TauntMode.CUSTOM);
    }

    @Oa7hExclude
    @Override
    public void onEnable() {
        totems.clear();
        lastAnnounced.clear();
        synchronized (outbox) {
            outbox.clear();
        }
        streak = 0;
        lastKillMs = 0L;
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        onEnable();
    }

    @Oa7hExclude
    @Subscribe
    public void onTotem(TotemEvent event) {
        Player player = event.getPlayer();
        if (player == null || !eligible(player)) return;
        totems.merge(player.getUUID(), 1, Integer::sum);
    }

    @Oa7hExclude
    @Subscribe
    public void onDeath(DeathEvent event) {

        if (!(event.getEntity() instanceof Player player) || !eligible(player)) return;

        UUID id = player.getUUID();
        long now = System.nanoTime() / 1_000_000L;
        Long previous = lastAnnounced.get(id);
        if (previous != null && now - previous < targetCooldown.getValue()) return;
        lastAnnounced.put(id, now);

        if (now - lastKillMs > streakTimeout.getValue()) streak = 0;
        streak++;
        lastKillMs = now;

        String message = pickTaunt(player.getGameProfile().name(), totems.getOrDefault(id, 0), streak);
        totems.remove(id);
        if (message == null || message.isBlank()) return;
        if (Booger.yegouManager != null && Booger.yegouManager.isYegou(player.getGameProfile().name())) {
            message = message + " 击杀野狗!!!!";
        }
        synchronized (outbox) {
            outbox.add(message);
        }
    }

    @Oa7hExclude
    @Subscribe
    public void onTick(TickEvent.Post event) {
        if (nullCheck() || mc.getConnection() == null) return;
        long now = System.nanoTime() / 1_000_000L;
        if (now - lastSentMs < sendDelay.getValue()) return;

        String message;
        synchronized (outbox) {
            message = outbox.poll();
        }
        if (message == null) return;
        lastSentMs = now;

        String payload = message.length() > 256 ? message.substring(0, 256) : message;
        if (antiSpam.getValue()) {
            payload = payload + " " + randomLetters();
        }
        if (sendMode.getValue() == SendMode.PRIVATE) {
            mc.getConnection().sendCommand("msg " + payload);
        } else {
            mc.getConnection().sendChat(payload);
        }
    }

    @Oa7hExclude
    private String pickTaunt(String name, int totemCount, int currentStreak) {
        TauntMode selected = mode.getValue();
        if (selected == TauntMode.CUSTOM) return fill(custom.getValue(), name, totemCount);
        if (selected == TauntMode.COUNT) {
            return currentStreak <= COUNT_LADDER.size()
                    ? String.format("@%s，%s!!你已被LaLa客户端击毙。", name, COUNT_LADDER.get(currentStreak - 1))
                    : String.format("@%s，%d连杀!!你已被LaLa客户端击毙。", name, currentStreak);
        }
        List<String> pool = selected == TauntMode.RANDOM ? ALL_POOLED : POOLS.get(selected);
        if (pool == null || pool.isEmpty()) return null;
        return fill(pool.get(ThreadLocalRandom.current().nextInt(pool.size())), name, totemCount);
    }

    @Oa7hExclude
    private static String fill(String template, String name, int totemCount) {
        if (template == null) return null;
        return template.replace("%player%", name).replace("%totems%", Integer.toString(totemCount));
    }

    @Oa7hExclude
    private static String randomLetters() {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        return sb.toString();
    }

    @Oa7hExclude
    private boolean eligible(Player player) {
        if (mc.player == null || player == mc.player) return false;
        if (ignoreFriends.getValue() && Booger.friendManager != null
                && Booger.friendManager.isFriend(player)) return false;
        double limit = range.getValue();
        return limit <= 0.0 || mc.player.distanceToSqr(player) <= Mth.square(limit);
    }
}
