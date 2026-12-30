package com.daqem.questlines.client;

import com.daqem.questlines.client.BookKeys.Modifier;
import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookKeysTest {

    @Test
    void everyShortcutHasOneConfigOptionWithTodaysModifier() {
        Set<String> names = new HashSet<>();
        for (BookKeys.Default key : BookKeys.DEFAULTS) {
            assertTrue(names.add(key.name()), "duplicate " + key.name());
            assertTrue(key.name().matches("[a-z_]+"), key.name());
        }
        assertEquals(24, names.size());
        Map<String, Modifier> modifiers = BookKeys.DEFAULTS.stream().collect(Collectors.toMap(BookKeys.Default::name, BookKeys.Default::modifier));
        assertEquals(Modifier.ALT, modifiers.get("history_back"));
        assertEquals(Modifier.ALT, modifiers.get("history_forward"));
        assertEquals(Modifier.CTRL, modifiers.get("editor_undo"));
        assertEquals(Modifier.CTRL, modifiers.get("editor_find"));
        assertEquals(Modifier.NONE, modifiers.get("editor_delete"));
        assertEquals(Modifier.NONE, modifiers.get("fit"));
        // Shortcuts sharing a key tell themselves apart by modifier.
        for (BookKeys.Default a : BookKeys.DEFAULTS) {
            for (BookKeys.Default b : BookKeys.DEFAULTS) {
                if (a != b && a.key() == b.key() && !a.name().startsWith("editor") && !b.name().startsWith("editor")) {
                    assertTrue(a.modifier() != b.modifier(), a.name() + " and " + b.name());
                }
            }
        }
        assertEquals(InputConstants.KEY_LEFT, BookKeys.DEFAULTS.stream().filter(key -> key.name().equals("history_back")).findFirst().orElseThrow().key());
    }

    @Test
    void modifiersMatchTheHeldKeys() {
        // NONE: neither Ctrl nor Alt; Shift is ignored unless another shortcut on the key wants it.
        assertTrue(Modifier.NONE.matches(false, false, false, false));
        assertTrue(Modifier.NONE.matches(false, false, true, false));
        assertFalse(Modifier.NONE.matches(false, false, true, true));
        assertFalse(Modifier.NONE.matches(true, false, false, false));
        assertFalse(Modifier.NONE.matches(false, true, false, false));

        assertTrue(Modifier.ALT.matches(true, false, false, false));
        assertFalse(Modifier.ALT.matches(false, false, false, false));
        assertTrue(Modifier.CTRL.matches(false, true, false, false));
        assertFalse(Modifier.CTRL.matches(true, false, false, false));

        assertTrue(Modifier.SHIFT.matches(false, false, true, false));
        assertFalse(Modifier.SHIFT.matches(false, false, false, false));
        assertFalse(Modifier.SHIFT.matches(false, true, true, false));
        assertFalse(Modifier.SHIFT.matches(true, false, true, false));
    }
}
