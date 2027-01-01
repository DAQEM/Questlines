package com.daqem.questlines.test.command;

import com.daqem.questlines.editor.EditorServer;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Drives and observes the in-game editor's server side: {@code draft <player> <quest>} and
 * {@code editor state|check_files|<player> <action> [payload]}.
 */
final class EditorTestCommands {

    private EditorTestCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> draft() {
        return Commands.literal("draft")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(EditorTestCommands::draft)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> editor() {
        return Commands.literal("editor")
                .then(Commands.literal("state")
                        .executes(EditorTestCommands::editorState))
                .then(Commands.literal("check_files")
                        .executes(c -> EditorServer.checkFiles() ? 1 : 0))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("action", StringArgument.word())
                                .executes(c -> editor(c, ""))
                                .then(Commands.argument("payload", StringArgument.greedyString())
                                        .executes(c -> editor(c, StringArgument.getString(c, "payload"))))));
    }

    private static int draft(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Identifier id = IdentifierArgument.getId(context, "quest");
        boolean open = EditorServer.hasDraft(player);
        var doc = EditorServer.draftDocument(player, id);
        context.getSource().sendSuccess(() -> Component.literal("draft=" + open + " " + id + "=" + doc), false);
        return doc == null ? 0 : 1;
    }

    private static int editorState(CommandContext<CommandSourceStack> context) {
        String state = EditorServer.describe();
        context.getSource().sendSuccess(() -> Component.literal(state), false);
        return 1;
    }

    /**
     * Sends an editor request as the player's client would. {@code set <quest> <key> <json>} sends one changed
     * property of a draft document; the other actions and their payloads are read by {@link #request}.
     */
    private static int editor(CommandContext<CommandSourceStack> context, String payload) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        String action = StringArgument.getString(context, "action");
        ServerboundEditorPacket.Request request;
        if (action.equals("set")) {
            String[] parts = payload.split(" ", 3);
            Identifier id = Identifier.parse(parts[0]);
            var doc = EditorServer.draftDocument(player, id);
            if (doc == null) {
                return 0;
            }
            var changed = doc.deepCopy();
            changed.add(parts[1], JsonParser.parseString(parts[2]));
            var changes = new JsonObject();
            changes.add(id.toString(), changed);
            request = new ServerboundEditorPacket.Changes(changes.toString());
        } else {
            request = request(action, payload);
        }
        if (request == null) {
            context.getSource().sendFailure(Component.literal("Unknown editor action " + action));
            return 0;
        }
        EditorServer.simulate(player, request);
        return 1;
    }

    /**
     * An editor request from its action name and a JSON payload as the scenarios write them: {@code select
     * {"questline", "selection": [ids]}}, {@code takeover [ids]}, {@code resolve {"id", "keep": "mine"|"file"}},
     * {@code changes {changes}}, {@code save_template {"name", "template"}}, {@code delete_template <name>},
     * {@code close <session>}, or one of {@code open validate publish discard templates}. Null for an unknown action.
     */
    private static ServerboundEditorPacket.@Nullable Request request(String action, String payload) {
        return switch (action) {
            case "open" -> new ServerboundEditorPacket.Open();
            case "close" -> new ServerboundEditorPacket.Close(Integer.parseInt(payload.trim()));
            case "changes" -> new ServerboundEditorPacket.Changes(payload);
            case "validate" -> new ServerboundEditorPacket.Validate();
            case "publish" -> new ServerboundEditorPacket.Publish();
            case "discard" -> new ServerboundEditorPacket.Discard();
            case "select" -> {
                JsonObject data = JsonParser.parseString(payload).getAsJsonObject();
                String line = data.has("questline") ? data.get("questline").getAsString() : "";
                yield new ServerboundEditorPacket.Select(line.isEmpty() ? Optional.empty() : Optional.of(Identifier.parse(line)),
                        ids(data.getAsJsonArray("selection")));
            }
            case "takeover" -> new ServerboundEditorPacket.TakeOver(ids(JsonParser.parseString(payload).getAsJsonArray()));
            case "resolve" -> {
                JsonObject data = JsonParser.parseString(payload).getAsJsonObject();
                yield new ServerboundEditorPacket.Resolve(Identifier.parse(data.get("id").getAsString()),
                        "mine".equals(data.get("keep").getAsString()));
            }
            case "templates" -> new ServerboundEditorPacket.ListTemplates();
            case "save_template" -> {
                JsonObject data = JsonParser.parseString(payload).getAsJsonObject();
                yield new ServerboundEditorPacket.SaveTemplate(data.get("name").getAsString(), data.get("template").toString());
            }
            case "delete_template" -> new ServerboundEditorPacket.DeleteTemplate(payload);
            default -> null;
        };
    }

    private static List<Identifier> ids(@Nullable JsonArray array) {
        List<Identifier> ids = new ArrayList<>();
        if (array != null) {
            array.forEach(element -> ids.add(Identifier.parse(element.getAsString())));
        }
        return ids;
    }
}
