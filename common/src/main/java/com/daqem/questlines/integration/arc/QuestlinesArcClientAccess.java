package com.daqem.questlines.integration.arc;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side read-only view of synced quest progress, installed by {@code QuestlinesClient} so Arc conditions
 * (for example ItemRestrictions tooltips) can evaluate accurately on remote clients without pulling client classes
 * into common code or triggering Arc registry initialization.
 */
public final class QuestlinesArcClientAccess {

    public interface Access {
        boolean isQuestCompleted(Identifier questId);

        boolean isQuestActive(Identifier questId);

        boolean isQuestlineProgressMet(Identifier questlineId, int minCount, double minPercent);

        @Nullable Component questTitle(Identifier questId);

        @Nullable Component questlineTitle(Identifier questlineId);
    }

    private static final Access NOOP = new Access() {
        @Override
        public boolean isQuestCompleted(Identifier questId) {
            return false;
        }

        @Override
        public boolean isQuestActive(Identifier questId) {
            return false;
        }

        @Override
        public boolean isQuestlineProgressMet(Identifier questlineId, int minCount, double minPercent) {
            return false;
        }

        @Override
        public @Nullable Component questTitle(Identifier questId) {
            return null;
        }

        @Override
        public @Nullable Component questlineTitle(Identifier questlineId) {
            return null;
        }
    };

    private static volatile Access current = NOOP;

    private QuestlinesArcClientAccess() {
    }

    public static Access get() {
        return current;
    }

    public static void set(@Nullable Access access) {
        current = access != null ? access : NOOP;
    }
}
