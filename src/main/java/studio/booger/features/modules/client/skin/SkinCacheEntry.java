package studio.booger.features.modules.client.skin;

import net.minecraft.resources.Identifier;

public final class SkinCacheEntry {
    private static final long EXPIRE_TIME = 30L * 60L * 1000L;

    private final Identifier identifier;
    private final boolean slim;
    private final String playerName;
    private final long timestamp;
    private volatile boolean registered;

    public SkinCacheEntry(Identifier identifier, boolean slim, String playerName, long timestamp) {
        this.identifier = identifier;
        this.slim = slim;
        this.playerName = playerName;
        this.timestamp = timestamp;
    }

    public Identifier identifier() {
        return identifier;
    }

    public boolean slim() {
        return slim;
    }

    public String playerName() {
        return playerName;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() - timestamp > EXPIRE_TIME;
    }

    public boolean isRegistered() {
        return registered;
    }

    public void markRegistered() {
        registered = true;
    }
}
