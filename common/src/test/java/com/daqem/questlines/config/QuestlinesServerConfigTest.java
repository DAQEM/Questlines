package com.daqem.questlines.config;

import com.daqem.yamlconfig.api.config.entry.IConfigEntry;
import com.daqem.yamlconfig.api.exception.ConfigEntryValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The server config's keys, defaults and limits. */
class QuestlinesServerConfigTest {

    @Test
    void entriesHaveTheirDocumentedKeysAndDefaults() {
        QuestlinesServerConfig.ensureLoaded();
        Map<IConfigEntry<?>, Object> defaults = Map.ofEntries(
                Map.entry(QuestlinesServerConfig.GIVE_BOOK_ON_FIRST_JOIN, false),
                Map.entry(QuestlinesServerConfig.KEEP_BOOK_ON_DEATH, true),
                Map.entry(QuestlinesServerConfig.EDITOR_ENABLED, true),
                Map.entry(QuestlinesServerConfig.STATE_CHECK_INTERVAL, 20),
                Map.entry(QuestlinesServerConfig.USE_REWARD_INBOX, true),
                Map.entry(QuestlinesServerConfig.CRATES_ENABLED, true),
                Map.entry(QuestlinesServerConfig.CRATE_MOB_DROPS, true),
                Map.entry(QuestlinesServerConfig.TEAM_PROVIDER, "auto"),
                Map.entry(QuestlinesServerConfig.JOIN_POLICY, "highest"),
                Map.entry(QuestlinesServerConfig.LEAVE_POLICY, "personal"),
                Map.entry(QuestlinesServerConfig.QUEST_BOARD, true),
                Map.entry(QuestlinesServerConfig.SUBMISSION_STATION, true),
                Map.entry(QuestlinesServerConfig.QUEST_DISPLAY, true),
                Map.entry(QuestlinesServerConfig.QUEST_BARRIER, true),
                Map.entry(QuestlinesServerConfig.QUEST_DETECTOR, true),
                Map.entry(QuestlinesServerConfig.COLLECT_STATS, true));
        defaults.forEach((entry, value) -> assertEquals(value, entry.getDefaultValue(), entry.getKey()));

        assertEquals("give_on_first_join", QuestlinesServerConfig.GIVE_BOOK_ON_FIRST_JOIN.getKey());
        assertEquals("state_check_interval_ticks", QuestlinesServerConfig.STATE_CHECK_INTERVAL.getKey());
        assertEquals("use_reward_inbox", QuestlinesServerConfig.USE_REWARD_INBOX.getKey());
        assertEquals("mob_drops", QuestlinesServerConfig.CRATE_MOB_DROPS.getKey());
        assertEquals("provider", QuestlinesServerConfig.TEAM_PROVIDER.getKey());
        assertEquals("collect", QuestlinesServerConfig.COLLECT_STATS.getKey());
        assertEquals("enabled", QuestlinesServerConfig.EDITOR_ENABLED.getKey());
    }

    @Test
    void theStateCheckIntervalStaysBetweenOneTickAndTenSeconds() {
        IConfigEntry<Integer> interval = QuestlinesServerConfig.STATE_CHECK_INTERVAL;
        assertDoesNotThrow(() -> interval.validate(1));
        assertDoesNotThrow(() -> interval.validate(200));
        assertThrows(ConfigEntryValidationException.class, () -> interval.validate(0));
        assertThrows(ConfigEntryValidationException.class, () -> interval.validate(201));
    }

    @Test
    void namesMustNotBeEmptyOrTooLong() {
        assertThrows(ConfigEntryValidationException.class, () -> QuestlinesServerConfig.TEAM_PROVIDER.validate(""));
        assertThrows(ConfigEntryValidationException.class, () -> QuestlinesServerConfig.TEAM_PROVIDER.validate("x".repeat(65)));
        assertDoesNotThrow(() -> QuestlinesServerConfig.TEAM_PROVIDER.validate("scoreboard"));
        for (IConfigEntry<String> policy : List.of(QuestlinesServerConfig.JOIN_POLICY, QuestlinesServerConfig.LEAVE_POLICY)) {
            assertThrows(ConfigEntryValidationException.class, () -> policy.validate(""));
            assertThrows(ConfigEntryValidationException.class, () -> policy.validate("x".repeat(33)));
            assertDoesNotThrow(() -> policy.validate("copy"));
        }
    }

    @Test
    void theConfigIsBuilt() {
        assertEquals("questlines-server", QuestlinesServerConfig.CONFIG.getName());
    }
}
