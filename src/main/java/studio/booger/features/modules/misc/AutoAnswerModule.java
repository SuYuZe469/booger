package studio.booger.features.modules.misc;

import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;
import studio.booger.event.system.Subscribe;
import studio.booger.event.impl.entity.player.TickEvent;
import studio.booger.event.impl.network.PacketEvent;
import studio.booger.features.modules.Module;
import studio.booger.features.settings.Setting;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;

import java.util.HashMap;
import java.util.Map;

@Oa7hInclude
public class AutoAnswerModule extends Module {
    public static AutoAnswerModule INSTANCE;

    public final Setting<Boolean> autoAnswer = bool("AutoAnswer", true);

    private static final String[] ABC = new String[]{"A", "B", "C"};

    private static final Map<String, String> ASKS = new HashMap<>();
    static {
        ASKS.put("红石火把", "15");
        ASKS.put("猪被闪电", "僵尸猪人");
        ASKS.put("小箱子能", "27");
        ASKS.put("开服年份", "2020");
        ASKS.put("定位末地遗迹", "0");
        ASKS.put("爬行者被闪电", "高压爬行者");
        ASKS.put("大箱子能", "54");
        ASKS.put("羊驼会主动", "不会");
        ASKS.put("无限水", "3");
        ASKS.put("挖掘速度最快", "金镐");
        ASKS.put("凋灵死后", "下界之星");
        ASKS.put("苦力怕的官方", "爬行者");
        ASKS.put("南瓜的生长", "不需要");
        ASKS.put("定位末地", "0");
    }

    private boolean inQueueServer;

    public AutoAnswerModule() {
        super("AutoAnswer", "Answers queue-server questions automatically", Category.MISC);
        INSTANCE = this;
    }


    @Oa7hExclude
    @Subscribe
    private void onTick(TickEvent.Pre event) {
        if (nullCheck()) {
            inQueueServer = false;
            return;
        }
        inQueueServer = findItem(Items.COMPASS, false) != -1;
    }

    @Oa7hExclude
    @Subscribe
    private void onPacketReceive(PacketEvent.Receive event) {
        if (nullCheck() || mc.getConnection() == null) return;
        if (!autoAnswer.getValue()) return;
        if (!inQueueServer) return;

        if (event.getPacket() instanceof ClientboundSystemChatPacket packet) {
            String msg = packet.content().getString();
            for (Map.Entry<String, String> entry : ASKS.entrySet()) {
                if (msg.contains(entry.getKey())) {
                    for (String s : ABC) {
                        if (msg.contains(s + "." + entry.getValue())) {
                            sendAnswer(s.toLowerCase());
                            return;
                        }
                    }
                }
            }
        }
    }

    @Oa7hExclude
    @Override
    public void onDisable() {
        inQueueServer = false;
    }

    @Oa7hExclude
    private void sendAnswer(String answer) {
        mc.getConnection().sendChat(answer);
    }

    @Oa7hExclude
    private int findItem(Item item, boolean hotbarOnly) {
        int bound = hotbarOnly ? 9 : mc.player.getInventory().getContainerSize();
        for (int i = 0; i < bound; i++) {
            if (mc.player.getInventory().getItem(i).is(item)) return i;
        }
        return -1;
    }
}
