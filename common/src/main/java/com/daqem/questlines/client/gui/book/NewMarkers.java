package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.SeenQuests;
import com.daqem.questlines.client.data.SeenTracker;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * Which quests and questlines carry the "new" dot, and telling the seen tracker what the player looked at. An admin
 * viewing another player's book marks nothing as seen.
 */
final class NewMarkers {

    private NewMarkers() {
    }

    /** Whether the quest is newly unlocked or claimable and the player has not looked at it yet. */
    static boolean isNew(Identifier questId) {
        QuestView quest = ClientQuestData.quest(questId);
        return quest != null && SeenTracker.get().isNew(quest, ClientQuestData.state(questId));
    }

    /** Whether a questline has new quests not yet shown in this visit, for the sidebar dot. */
    static boolean hasUnviewed(Identifier questline) {
        SeenQuests seen = SeenTracker.get();
        for (QuestView quest : ClientQuestData.questsIn(questline)) {
            if (seen.isUnviewed(quest, ClientQuestData.state(quest.id()))) {
                return true;
            }
        }
        return false;
    }

    /** Records that these quests were on screen this frame. */
    static void viewed(Collection<Identifier> ids) {
        if (ClientAdminView.active()) {
            return;
        }
        SeenQuests seen = SeenTracker.get();
        for (Identifier id : ids) {
            QuestView quest = ClientQuestData.quest(id);
            if (quest != null) {
                seen.viewed(quest, ClientQuestData.state(id));
            }
        }
    }

    /** Clears the "new" dot of a quest the player hovered, opened or moved to. */
    static void markSeen(@Nullable QuestView quest) {
        if (quest != null && !ClientAdminView.active()) {
            SeenTracker.get().markSeen(quest, ClientQuestData.state(quest.id()));
        }
    }
}
