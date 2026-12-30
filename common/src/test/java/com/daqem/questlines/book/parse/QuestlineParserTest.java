package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Visibility;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QuestlineParserTest {

    private static final Identifier LINE = Identifier.fromNamespaceAndPath("pack", "getting_started");

    private static Questline parse(String json, QuestDefaults base) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return QuestlineParser.parse(new ParseContext(JsonOps.INSTANCE, LINE), object, base);
    }

    @Test
    void aFullQuestline() {
        Questline line = parse("""
                { "title": "Getting Started", "description": "First line\\nSecond line", "icon": "minecraft:oak_sapling",
                  "order": 4, "category": "main", "focus": "punch_a_tree", "defaults": { "visibility": "unlocked" },
                  "theme": "parchment" }""", QuestDefaults.DEFAULT);
        assertEquals(LINE, line.id());
        assertEquals("Getting Started", line.title().getString());
        assertEquals(List.of("First line", "Second line"), line.description().stream().map(c -> c.getString()).toList());
        assertSame(Items.OAK_SAPLING, line.icon().item().value());
        assertEquals(4, line.order());
        assertEquals(Identifier.fromNamespaceAndPath("pack", "main"), line.category());
        assertEquals(Identifier.fromNamespaceAndPath("pack", "getting_started/punch_a_tree"), line.focus());
        assertEquals(Visibility.UNLOCKED, line.defaults().visibility());
        assertTrue(line.appearance().theme().isPresent());
    }

    @Test
    void missingFieldsFallBack() {
        QuestDefaults base = new QuestDefaults(QuestDefaults.DEFAULT.shape(), 1.0F, Visibility.NEVER, ClaimMode.AUTO, false,
                QuestDefaults.DEFAULT.objectivesOrder(), QuestDefaults.DEFAULT.accept(), false, QuestDefaults.DEFAULT.scope());
        Questline line = parse("{ }", base);
        TranslatableContents title = assertInstanceOf(TranslatableContents.class, line.title().getContents());
        assertEquals("questline.pack.getting_started.title", title.getKey());
        assertEquals("Getting Started", title.getFallback());
        assertTrue(line.description().isEmpty());
        assertNull(line.icon());
        assertEquals(0, line.order());
        assertNull(line.category());
        assertNull(line.focus());
        assertSame(base, line.defaults(), "without defaults the book's are used");
        assertEquals(Appearance.NONE, line.appearance());
    }

    @Test
    void defaultsLayerOverTheBookDefaults() {
        QuestDefaults base = new QuestDefaults(QuestDefaults.DEFAULT.shape(), 1.0F, Visibility.ALWAYS, ClaimMode.AUTO, false,
                QuestDefaults.DEFAULT.objectivesOrder(), QuestDefaults.DEFAULT.accept(), false, QuestDefaults.DEFAULT.scope());
        Questline line = parse("{ \"defaults\": { \"visible\": \"never\" } }", base);
        assertEquals(Visibility.NEVER, line.defaults().visibility());
        assertEquals(ClaimMode.AUTO, line.defaults().claim());
    }

    @Test
    void referencesMayNameOtherNamespacesAndFolders() {
        Questline line = parse("{ \"category\": \"other:side\", \"focus\": \"elsewhere/quest\" }", QuestDefaults.DEFAULT);
        assertEquals(Identifier.fromNamespaceAndPath("other", "side"), line.category());
        assertEquals(Identifier.fromNamespaceAndPath("pack", "elsewhere/quest"), line.focus());
        Questline blank = parse("{ \"category\": \"  \", \"focus\": \"\" }", QuestDefaults.DEFAULT);
        assertNull(blank.category());
        assertNull(blank.focus());
    }

    @Test
    void invalidDefaultsNameTheirField() {
        RuntimeException error = assertThrows(RuntimeException.class, () -> parse("{ \"defaults\": { \"shape\": \"star\" } }", QuestDefaults.DEFAULT));
        assertEquals("defaults.shape", FieldException.fieldOf(error));
    }

    @Test
    void unknownDecorationsAreRejected() {
        RuntimeException error = assertThrows(RuntimeException.class,
                () -> parse("{ \"decorations\": [{ \"type\": \"no_such_decoration\" }] }", QuestDefaults.DEFAULT));
        assertEquals("decorations[0]", FieldException.fieldOf(error));
        assertTrue(error.getMessage().contains("Unknown decoration no_such_decoration"), error.getMessage());
    }

    @Test
    void implicitQuestlinesComeLastWithAPrettifiedTitle() {
        Questline line = QuestlineParser.implicit(Identifier.fromNamespaceAndPath("pack", "the_nether"), QuestDefaults.DEFAULT);
        assertEquals(1000, line.order());
        assertEquals("The Nether", ((TranslatableContents) line.title().getContents()).getFallback());
        assertTrue(line.description().isEmpty());
        assertNull(line.icon());
        assertSame(QuestDefaults.DEFAULT, line.defaults());
    }
}
