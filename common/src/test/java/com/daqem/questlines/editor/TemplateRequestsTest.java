package com.daqem.questlines.editor;

import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.google.gson.JsonSyntaxException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The checks of the editor's save template request, made before the template directory or the player is touched. So
 * the request runs here without a player: a refused template never reaches either. Listing, saving and deleting the
 * files themselves are {@link Templates}' work, see {@code TemplatesTest}.
 */
class TemplateRequestsTest {

    private static void save(String template) throws Exception {
        TemplateRequests.save(null, "token", new ServerboundEditorPacket.SaveTemplate("machines", template));
    }

    @Test
    void aTemplateWithoutAUsableQuestIsRefused() {
        for (String template : List.of("{}", "{\"title\": \"Machines\"}", "{\"quests\": []}", "{\"quests\": {}}",
                "{\"quests\": {\"t1\": \"not an object\"}}", "{\"quests\": {\"Not A Name\": {\"title\": \"T1\"}}}")) {
            BookFilesException error = assertThrows(BookFilesException.class, () -> save(template), template);
            assertEquals("questlines.editor.error.empty_template", error.key(), template);
            assertEquals("A template needs at least one quest", error.getMessage(), template);
        }
    }

    @Test
    void aTemplateThatIsNotAJsonObjectIsRefused() {
        assertThrows(IllegalStateException.class, () -> save("[{\"title\": \"T1\"}]"));
        assertThrows(JsonSyntaxException.class, () -> save("{\"quests\": "));
    }
}
