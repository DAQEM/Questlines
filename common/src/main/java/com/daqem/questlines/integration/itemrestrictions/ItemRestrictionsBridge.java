package com.daqem.questlines.integration.itemrestrictions;

import com.daqem.itemrestrictions.data.ItemRestrictionManager;
import com.daqem.itemrestrictions.data.RestrictionUnlocks;
import com.daqem.itemrestrictions.data.UnlockReference;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.integration.arc.QuestActiveCondition;
import com.daqem.questlines.integration.arc.QuestCompletedCondition;
import com.daqem.questlines.integration.arc.QuestlineProgressCondition;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.integration.arc.QuestlinesArcClientAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Direct bindings against ItemRestrictions' {@link RestrictionUnlocks} API. Only loaded when ItemRestrictions is
 * present.
 */
final class ItemRestrictionsBridge {

    private ItemRestrictionsBridge() {
    }

    static void init() {
        RestrictionUnlocks.register(
                QuestlinesArc.QUEST_COMPLETED.getIdentifier(),
                (player, condition) -> condition instanceof QuestCompletedCondition c && canSeeQuest(player, c.questId()),
                (player, condition) -> {
                    if (!(condition instanceof QuestCompletedCondition c) || !c.isInverted()) {
                        return Optional.empty();
                    }
                    Identifier questId = canonicalQuestId(player, c.questId());
                    return Optional.of(new UnlockReference(ItemRestrictionsCompat.QUEST_UNLOCK_KIND, questId, questTitle(player, questId)));
                });

        RestrictionUnlocks.register(
                QuestlinesArc.QUEST_ACTIVE.getIdentifier(),
                (player, condition) -> condition instanceof QuestActiveCondition c && canSeeQuest(player, c.questId()),
                (player, condition) -> Optional.empty());

        RestrictionUnlocks.register(
                QuestlinesArc.QUESTLINE_PROGRESS.getIdentifier(),
                (player, condition) -> condition instanceof QuestlineProgressCondition c && canSeeQuestline(player, c.questlineId()),
                (player, condition) -> Optional.empty());

        RestrictionUnlocks.register(
                QuestlinesArc.HAS_STAGE.getIdentifier(),
                (player, condition) -> true,
                (player, condition) -> Optional.empty());
    }

    static void syncTo(ServerPlayer player) {
        ItemRestrictionManager.getInstance().syncTo(player);
    }

    private static boolean canSeeQuest(Player player, Identifier questId) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        return quest != null && QuestStates.isVisible(book, QuestEngine.data(serverPlayer), quest);
    }

    private static boolean canSeeQuestline(Player player, Identifier questlineId) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        QuestBook book = QuestBook.get();
        Questline line = book.questline(questlineId);
        if (line == null) {
            return false;
        }
        var data = QuestEngine.data(serverPlayer);
        for (Quest quest : book.questsIn(questlineId)) {
            if (QuestStates.isVisible(book, data, quest)) {
                return true;
            }
        }
        return false;
    }

    private static Identifier canonicalQuestId(Player player, Identifier questId) {
        return player instanceof ServerPlayer ? QuestBook.get().resolveQuestId(questId) : questId;
    }

    private static Component questTitle(Player player, Identifier questId) {
        if (player instanceof ServerPlayer) {
            Quest quest = QuestBook.get().quest(questId);
            if (quest != null) {
                return quest.title();
            }
        }
        Component clientTitle = QuestlinesArcClientAccess.get().questTitle(questId);
        return clientTitle != null ? clientTitle : Component.literal(questId.toString());
    }
}
