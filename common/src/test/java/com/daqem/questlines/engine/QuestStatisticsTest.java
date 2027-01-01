package com.daqem.questlines.engine;

import com.daqem.questlines.config.QuestlinesServerConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The parts of {@link QuestStatistics} that do not read world data: the config switch. */
class QuestStatisticsTest {

    @Test
    void collectionFollowsTheServerConfig() {
        boolean before = QuestlinesServerConfig.COLLECT_STATS.get();
        try {
            QuestlinesServerConfig.COLLECT_STATS.set(true);
            assertTrue(QuestStatistics.enabled());
            QuestlinesServerConfig.COLLECT_STATS.set(false);
            assertFalse(QuestStatistics.enabled());
        } finally {
            QuestlinesServerConfig.COLLECT_STATS.set(before);
        }
    }
}
