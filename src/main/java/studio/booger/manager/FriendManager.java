package studio.booger.manager;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import studio.booger.Booger;
import studio.booger.features.modules.misc.FriendModule;
import studio.booger.util.traits.Jsonable;
import net.minecraft.world.entity.player.Player;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hExclude;
import tech.Oa7hTeam.obfuscate.nativeobf.Oa7hInclude;

import java.util.ArrayList;
import java.util.List;

@Oa7hInclude
public class FriendManager implements Jsonable {
    private final List<String> friends = new ArrayList<>();

    @Oa7hExclude
    public void init() {
        Booger.configManager.addConfig(this);

        Booger.configManager.migrateLegacyFriendFile();
    }

    public boolean isFriend(String name) {
        if (name == null || name.isBlank()) return false;
        if (!FriendModule.isFriendFeatureEnabled()) return false;
        return isManualFriend(name);
    }

    public boolean isManualFriend(String name) {
        return name != null && this.friends.stream().anyMatch(friend -> friend.equalsIgnoreCase(name));
    }

    public boolean isFriend(Player player) {
        return this.isFriend(player.getGameProfile().name());
    }

    public boolean addFriend(String name) {
        if (name != null && !name.isBlank()
                && !isManualFriend(name)) {
            this.friends.add(name);
            syncDefaultFriend();
            return true;
        }
        return false;
    }

    public void removeFriend(String name) {
        if (friends.removeIf(s -> s.equalsIgnoreCase(name))) {
            syncDefaultFriend();
        }
    }

    public void clearFriends() {
        if (friends.isEmpty()) return;
        friends.clear();
        syncDefaultFriend();
    }

    public List<String> getFriends() {
        return this.friends;
    }

    @Override
    @Oa7hExclude
    public JsonElement toJson() {
        JsonObject object = new JsonObject();
        JsonArray array = new JsonArray();
        for (String friend : friends) {
            array.add(friend);
        }
        object.add("friends", array);
        return object;
    }

    @Override
    @Oa7hExclude
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()
                || !element.getAsJsonObject().has("friends")) return;
        friends.clear();
        for (JsonElement e : element.getAsJsonObject().get("friends").getAsJsonArray()) {
            friends.add(e.getAsString());
        }
        syncDefaultFriend();
    }

    @Oa7hExclude
    private void syncDefaultFriend() {
        if (Booger.configManager != null) {
            Booger.configManager.saveDefaultFriend();
        }
    }

    @Override
    @Oa7hExclude
    public String getFileName() {
        return "friends/DefaultFriend.json";
    }
}
