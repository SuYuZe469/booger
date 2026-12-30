package studio.booger.manager;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import studio.booger.Booger;
import studio.booger.features.Feature;
import studio.booger.features.commands.Command;
import studio.booger.features.commands.impl.*;
import studio.booger.util.traits.Jsonable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.*;

import static studio.booger.features.commands.Command.SINGLE_FAILURE;
import static studio.booger.features.commands.MessageSignatures.GENERAL;
import static studio.booger.features.commands.MessageSignatures.SUCCESS;

public class CommandManager extends Feature implements Jsonable {
    private static final Logger LOGGER = LogManager.getLogger("Commands");

    private final CommandDispatcher<CommandManager> dispatcher = new CommandDispatcher<>();
    private final Map<String, Command> commandAliasMap = new LinkedHashMap<>();
    private final List<Command> commandList = new LinkedList<>();

    private String commandPrefix = ".";

    public CommandManager() {
        super("Commands");
    }

    public void init() {
        register(new BindCommand());
        register(new ConfigCommand());
        register(new DrawnCommand());
        register(new FakePlayerCommand());
        register(new FriendCommand());
        register(new HelpCommand());
        register(new BindListCommand());
        register(new HoprcCommand());
        register(new KitCommand());
        register(new PrefixCommand());
        register(new ResetGuiCommand());
        register(new ToggleCommand());
        register(new YegouCommand());

        LOGGER.info("Registered {} commands", commandList.size());
        Booger.configManager.addConfig(this);
    }

    public void onChatSent(String message) {
        try {
            int result = dispatcher.execute(message.substring(commandPrefix.length()).trim(), this);

            if (result == SINGLE_FAILURE) {
                Command.sendMessage("{red} Failed to execute command", SUCCESS);
            }
        } catch (CommandSyntaxException e) {
            LOGGER.error("Failed to execute command", e);
            Command.sendMessage("{red} %s", GENERAL, e.getMessage());
        }
    }

    public void register(Command command) {
        commandList.add(command);
        for (String alias : command.getAliases()) {
            commandAliasMap.put(alias, command);
            LiteralArgumentBuilder<CommandManager> builder = Command.literal(alias);
            command.createArgumentBuilder(builder);
            dispatcher.register(builder);
        }
    }

    public void setCommandPrefix(String commandPrefix) {
        this.commandPrefix = commandPrefix;
    }

    public String getCommandPrefix() {
        return commandPrefix;
    }

    public Command getCommand(String alias) {
        return commandAliasMap.get(alias);
    }

    public Set<String> getCommandAliases() {
        return commandAliasMap.keySet();
    }

    public List<Command> getCommands() {
        return commandList;
    }

    public CommandDispatcher<CommandManager> getDispatcher() {
        return dispatcher;
    }

    @Override
    public JsonElement toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("prefix", commandPrefix);
        if (getCommand("hoprc") instanceof HoprcCommand hoprc) {
            JsonObject hoprcObject = new JsonObject();
            hoprcObject.addProperty("enabled", hoprc.isEnabledState());
            hoprcObject.addProperty("check", hoprc.isCheckEnabled());
            object.add("hoprc", hoprcObject);
        }
        return object;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) return;

        JsonObject object = element.getAsJsonObject();

        if (object.has("prefix")) {
            setCommandPrefix(object.get("prefix").getAsString());
        }

        if (object.has("hoprc") && object.get("hoprc").isJsonObject()
                && getCommand("hoprc") instanceof HoprcCommand hoprc) {
            JsonObject hoprcObject = object.getAsJsonObject("hoprc");
            boolean enabled = hoprcObject.has("enabled")
                    && hoprcObject.get("enabled").getAsBoolean();
            boolean check = !hoprcObject.has("check")
                    || hoprcObject.get("check").getAsBoolean();
            hoprc.restoreState(enabled, check);
        }
    }

    @Override
    public String getFileName() {
        return "commands.json";
    }
}
