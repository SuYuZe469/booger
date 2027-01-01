package studio.booger.manager;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import studio.booger.Booger;
import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.event.impl.render.Render3DEvent;
import studio.booger.features.commands.ModuleCommand;
import studio.booger.features.modules.Module;
import studio.booger.features.modules.client.*;
import studio.booger.features.modules.combat.*;
import studio.booger.features.modules.hud.*;
import studio.booger.features.modules.misc.*;
import studio.booger.features.modules.movement.HighJumpModule;
import studio.booger.features.modules.movement.TeleportModule;
import studio.booger.features.modules.movement.StepModule;
import studio.booger.features.modules.movement.AccelerationModule;
import studio.booger.features.modules.movement.NoWebModule;
import studio.booger.features.modules.movement.BurrowMoveModule;
import studio.booger.features.modules.movement.ScaffoldModule;
import studio.booger.features.modules.movement.SprintModule;
import studio.booger.features.modules.movement.NoSlowModule;
import studio.booger.features.modules.movement.NoPushModule;
import studio.booger.features.modules.movement.NoJumpDelayModule;
import studio.booger.features.modules.movement.InvMoveModule;
import studio.booger.features.modules.movement.VelocityModule;
import studio.booger.features.modules.player.*;
import studio.booger.features.modules.render.*;
import studio.booger.features.modules.movement.HoleSnapModule;
import studio.booger.features.modules.movement.ElytraFlyModule;
import studio.booger.features.modules.movement.PearlClipModule;
import studio.booger.features.modules.movement.VClipModule;
import studio.booger.features.modules.movement.FlightModule;
import studio.booger.util.traits.Jsonable;
import studio.booger.util.traits.Util;
import tech.Oa7hTeam.obfuscate.vm.Virtualize;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Stream;

public class ModuleManager implements Jsonable, Util {

    private static final Logger LOGGER = LoggerFactory.getLogger("ModuleManager");

    private final Map<Class<? extends Module>, Module> fastRegistry = new HashMap<>();
    private final List<Module> modules = new ArrayList<>();

    @Virtualize
    public void init() {
        register(new WatermarkHudModule());
        register(new CoordinatesHudModule());
        register(new AutoRegearHudModule());
        register(new ArrayListHudModule());
        register(new ArmorHudModule());
        register(new InventoryHudModule());
        register(new FpsHudModule());
        register(new TpsHudModule());
        register(new PingHudModule());
        register(new SpeedHudModule());
        register(new MaceGodModule());
        register(new NoSoundModule());
        register(new AntiAimModule());
        register(new PingReporterModule());
        register(new GodModeModule());
        register(new BowKillerModule());
        register(new TextRadarHudModule());
        register(new TotemHudModule());
        register(new HudEditorModule());
        register(new AntiCheatModule());
        register(new ClientSetting());
        register(new AntiCrashModule());
        register(new SilentDisconnectModule());
        register(new AntiPush());
        register(new FontModule());
        register(new ClickGuiModule());
        register(new XCarryModule());
        register(new DescModule());
        register(new AutoCrystalBaseModule());
        register(new NotificationsModule());
        register(new SkinModule());

        register(new CriticalsModule());
        register(new AutoRegearModule());
        register(new AutoXPModule());
        register(new PvpInfoHudModule());
        register(new BindListModule());
        register(new AntiRegearModule());
        register(new OffhandModule());
        register(new CrystalChamsModule());
        register(new DeadESPModule());
        register(new FriendModule());
        register(new FakePlayerModule());
        register(new ChatModule());
        register(new HoleKickModule());
        register(new PunctuationModule());
        register(new AutoEZModule());
        register(new TooltipsModule());
        register(new TipsModule());
        register(new NoPacketModule());
        register(new ESP2DModule());
        register(new AntiHungerModule());
        register(new RespawnSpoofModule());
        register(new AutoAnswerModule());
        register(new StepModule());
        register(new HighJumpModule());
        register(new TeleportModule());
        register(new TimerModule());
        register(new ReplenishModule());
        register(new AccelerationModule());
        register(new NoWebModule());
        register(new SelfTrapModule());
        register(new BlinkModule());
        register(new BurrowMoveModule());
        register(new ScaffoldModule());
        register(new SprintModule());
        register(new NoSlowModule());
        register(new NoPushModule());
        register(new NoJumpDelayModule());
        register(new InvMoveModule());
        register(new DebugModule());
        register(new HoleSnapModule());
        register(new ElytraFlyModule());
        register(new PearlClipModule());
        register(new VClipModule());
        register(new FlightModule());
        register(new FastPlaceModule());
        register(new VelocityModule());
        register(new BlockHighlightModule());
        register(new TracersModule());
        register(new ParticleModule());
        register(new AutoSpearModule());
        register(new CameraModule());
        register(new NoRenderModule());
        register(new ShaderModule());
        register(new ViewModelModule());
        register(new LogESPModule());
        register(new PopChamsModule());
        register(new HoleESPModule());
        register(new WeatherModule());
        register(new AmbienceModule());
        register(new FullbrightModule());
        register(new FollowerModule());
        register(new NametagsModule());
        register(new PlaceRenderModule());
        register(new NoFallModule());
        register(new NoEffectModule());
        register(new GhostHandModule());
        register(new CrystalAuraModule());
        register(new AutoPotModule());
        register(new SwitchEatModule());
        register(new PacketEatModule());
        register(new AutoRespawnModule());
        register(new AutoWalkModule());
        register(new MineTweakModule());
        register(new MultiTaskModule());
        register(new PistonCrystalModule());
        register(new ReachModule());
        register(new AutoArmorModule());
        register(new AutoAnchorModule());
        register(new SpeedMineModule());
        register(new AutoMineModule());
        register(new KeyPearlModule());
        register(new KillAuraModule());
        register(new SurroundModule());
        register(new AutoTrapModule());
        register(new AutoWebModule());
        register(new BlockLagModule());

        LOGGER.info("Registered {} modules", modules.size());

        for (Module module : modules) {

            if (module instanceof FakePlayerModule) continue;
            Booger.commandManager.register(new ModuleCommand(module));
        }

        Booger.configManager.addConfig(this);
    }

    public void register(Module module) {
        getModules().add(module);
        fastRegistry.put(module.getClass(), module);
    }

    public List<Module> getModules() {
        return modules;
    }

    public Stream<Module> stream() {
        return getModules().stream();
    }

    @SuppressWarnings("unchecked")
    public <T extends Module> T getModuleByClass(Class<T> clazz) {
        return (T) fastRegistry.get(clazz);
    }

    public Module getModuleByName(String name) {
        for (Module module : getModules()) {
            if (module.getName().equalsIgnoreCase(name)) return module;
        }
        return null;
    }

    public Module getModuleByDisplayName(String display) {
        for (Module module : getModules()) {
            if (module.getDisplayName().equalsIgnoreCase(display)) return module;
        }
        return null;
    }

    public List<Module> getModulesByCategory(Module.Category category) {
        List<Module> result = new ArrayList<>();
        for (Module module : getModules()) {
            if (module.getCategory() == category) result.add(module);
        }
        return result;
    }

    public List<Module.Category> getCategories() {
        return Arrays.asList(Module.Category.values());
    }

    public void onLoad() {
        for (Module module : getModules()) module.onLoad();
    }

    public void onTick() {

        updateHoldBindings();
        for (Module module : getModules()) {
            if (module.isEnabled()) module.onTick();
        }
    }

    private void updateHoldBindings() {
        if (mc.screen != null) return;
        for (Module module : getModules()) {
            if (module.getBindMode() != Module.BindMode.HOLD) continue;
            if (module.getBind().isEmpty()) continue;
            boolean down = module.getBind().isDown();
            if (down && !module.isEnabled()) module.enable();
            else if (!down && module.isEnabled()) module.disable();
        }
    }

    public void onRender2D(Render2DEvent event) {
        for (Module module : getModules()) {
            if (module.isEnabled()) module.onRender2D(event);
        }
    }

    public void onRender3D(Render3DEvent event) {
        for (Module module : getModules()) {
            if (module.isEnabled()) module.onRender3D(event);
        }
    }

    public void onUnload() {
        for (Module module : getModules()) EVENT_BUS.unregister(module);
        for (Module module : getModules()) module.onUnload();
    }

    public void onKeyPressed(int key) {
        if (key <= 0 || mc.screen != null) return;
        for (Module module : getModules()) {
            if (module.getBind().getKey() == key
                    && module.getBindMode() == Module.BindMode.TOGGLE) {
                module.toggle();
            }
        }
    }

    public void onKeyInput(int key, int action) {
        if (key <= 0 || mc.screen != null) return;
        for (Module module : getModules()) {
            if (module.getBind().getKey() != key
                    || module.getBindMode() != Module.BindMode.HOLD) continue;
            if (action == 1) module.enable();
            else if (action == 0) module.disable();
        }
        if (action == 1) onKeyPressed(key);
    }

    public void onMouseClicked(int button) {
        onMouseInput(button, 1);
    }

    public void onMouseInput(int button, int action) {
        if (mc.screen != null) return;
        int key = -button - 2;
        for (Module module : getModules()) {
            if (module.getBind().getKey() != key) continue;
            if (module.getBindMode() == Module.BindMode.HOLD) {
                if (action == 1) module.enable();
                else if (action == 0) module.disable();
            } else if (action == 1) {
                module.toggle();
            }
        }
    }

    @Override
    public JsonElement toJson() {
        JsonObject object = new JsonObject();
        for (Module module : getModules()) {
            object.add(module.getName(), module.toJson());
        }
        return object;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || element.isJsonNull()) return;
        migrateLegacyDescaption(element.getAsJsonObject());
        migrateLegacyHudNames(element.getAsJsonObject());
        migrateClientInteractionSettings(element.getAsJsonObject());
        migrateAutoCrystalSettings(element.getAsJsonObject());
        for (Module module : getModules()) {
            module.fromJson(element.getAsJsonObject().get(module.getName()));
        }
    }

    private static void migrateLegacyDescaption(JsonObject modules) {
        if (!modules.has("Desc") && modules.has("Descaption")) {
            modules.add("Desc", modules.get("Descaption").deepCopy());
        }
    }

    private static void migrateLegacyHudNames(JsonObject modules) {
        if (!modules.has("Regear") && modules.has("AutoRegearHud")) {
            modules.add("Regear", modules.get("AutoRegearHud").deepCopy());
        }
    }

    private static void migrateClientInteractionSettings(JsonObject modules) {
        JsonElement oldElement = modules.get("ClientSetting");
        if (oldElement == null || !oldElement.isJsonObject()) return;

        JsonObject antiCheat = modules.has("AntiCheat") && modules.get("AntiCheat").isJsonObject()
                ? modules.getAsJsonObject("AntiCheat")
                : new JsonObject();
        String[] names = {"RotateMode", "RotateSpeed", "MoveFix", "SwitchMode", "PlaceRange"};
        JsonObject old = oldElement.getAsJsonObject();
        for (String name : names) {
            if (old.has(name) && !antiCheat.has(name)) {
                antiCheat.add(name, old.get(name).deepCopy());
            }
        }
        modules.add("AntiCheat", antiCheat);
    }

    private static void migrateAutoCrystalSettings(JsonObject modules) {
        JsonElement legacyElement = modules.get("CrystalBot");
        if (legacyElement != null && legacyElement.isJsonObject()) {
            JsonObject legacy = legacyElement.getAsJsonObject();
            JsonObject migrated = modules.has("AutoCrystal") && modules.get("AutoCrystal").isJsonObject()
                    ? modules.getAsJsonObject("AutoCrystal")
                    : legacy.deepCopy();
            if (!migrated.has("SetDead") && legacy.has("Remove")) {
                migrated.add("SetDead", legacy.get("Remove").deepCopy());
            }
            JsonElement displayName = migrated.get("DisplayName");
            if (displayName != null && displayName.isJsonPrimitive()
                    && "CrystalBot".equalsIgnoreCase(displayName.getAsString())) {
                migrated.addProperty("DisplayName", "AutoCrystal");
            }
            modules.add("AutoCrystal", migrated);
        }

        JsonElement element = modules.get("AutoCrystal");
        if (element == null || !element.isJsonObject()) return;
        JsonObject autoCrystal = element.getAsJsonObject();

        if (autoCrystal.has("SetDead") && !autoCrystal.has("SetDeadMode")) {
            autoCrystal.addProperty("SetDeadMode", "KILL");
        }
    }

    @Override
    public String getFileName() {
        return "modules.json";
    }
}
