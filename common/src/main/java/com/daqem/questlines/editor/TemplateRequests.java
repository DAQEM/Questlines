package com.daqem.questlines.editor;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Path;

/**
 * The editor's quest template requests: list, save and delete the templates in {@code config/questlines/templates},
 * see {@link Templates}. Each answers with the new list.
 */
final class TemplateRequests {

    private TemplateRequests() {
    }

    /** Answers {@link ServerboundEditorPacket.ListTemplates}. */
    static void list(ServerPlayer player, String token) throws IOException {
        sendList(player, token);
    }

    /** Answers {@link ServerboundEditorPacket.DeleteTemplate}. */
    static void delete(ServerPlayer player, String token, String name) throws IOException {
        Templates.delete(directory(), name);
        sendList(player, token);
    }

    /** Answers {@link ServerboundEditorPacket.SaveTemplate}. */
    static void save(ServerPlayer player, String token, ServerboundEditorPacket.SaveTemplate request) throws IOException {
        String name = request.name();
        JsonObject template = JsonParser.parseString(request.template()).getAsJsonObject();
        if (Templates.quests(template).isEmpty()) {
            throw new BookFilesException("questlines.editor.error.empty_template", "A template needs at least one quest");
        }
        Path file = Templates.save(directory(), name, template);
        Questlines.API.LOGGER.info("{} saved the quest template {}", player.getScoreboardName(), file);
        sendList(player, token);
        EditorPayloads.send(player, token, ClientboundEditorPacket.Notice.of("questlines.editor.notice.template_saved", name));
    }

    private static void sendList(ServerPlayer player, String token) throws IOException {
        JsonArray list = new JsonArray();
        Templates.list(directory()).forEach(list::add);
        EditorPayloads.send(player, token, new ClientboundEditorPacket.Templates(list.toString()));
    }

    private static Path directory() {
        return Templates.directory(BookLoader.configDirectory());
    }
}
