package com.daqem.questlines.block;

import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.yamlconfig.api.config.entry.IConfigEntry;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The five world blocks. Each can be switched off in {@code questlines-server.yaml}; clients learn which are off from
 * {@link com.daqem.questlines.network.ClientboundWorldBlocksPacket}.
 */
public enum WorldBlockType {
    QUEST_BOARD("quest_board", WorldBlockSettings.BOARD),
    SUBMISSION_STATION("submission_station", WorldBlockSettings.STATION),
    QUEST_DISPLAY("quest_display", WorldBlockSettings.DISPLAY),
    QUEST_BARRIER("quest_barrier", WorldBlockSettings.BARRIER),
    QUEST_DETECTOR("quest_detector", WorldBlockSettings.DETECTOR);

    /** Disabled blocks as the server last told this client. */
    private static volatile int clientDisabled;

    private final String id;
    private final List<WorldBlockSettings.Setting> settings;

    WorldBlockType(String id, List<WorldBlockSettings.Setting> settings) {
        this.id = id;
        this.settings = settings;
    }

    public String id() {
        return id;
    }

    public List<WorldBlockSettings.Setting> settings() {
        return settings;
    }

    private IConfigEntry<Boolean> config() {
        return switch (this) {
            case QUEST_BOARD -> QuestlinesServerConfig.QUEST_BOARD;
            case SUBMISSION_STATION -> QuestlinesServerConfig.SUBMISSION_STATION;
            case QUEST_DISPLAY -> QuestlinesServerConfig.QUEST_DISPLAY;
            case QUEST_BARRIER -> QuestlinesServerConfig.QUEST_BARRIER;
            case QUEST_DETECTOR -> QuestlinesServerConfig.QUEST_DETECTOR;
        };
    }

    /** Whether the server config enables the block. Only call on the server. */
    public boolean enabled() {
        return config().get();
    }

    /** Whether the block is enabled, from the server config or, on a client level, the synced state. */
    public boolean enabled(Level level) {
        return level.isClientSide() ? (clientDisabled & (1 << ordinal())) == 0 : enabled();
    }

    /** The disabled blocks as a bit mask, sent to clients. */
    public static int disabledMask() {
        int mask = 0;
        for (WorldBlockType type : values()) {
            if (!type.enabled()) {
                mask |= 1 << type.ordinal();
            }
        }
        return mask;
    }

    public static void setClientDisabled(int mask) {
        clientDisabled = mask;
    }
}
