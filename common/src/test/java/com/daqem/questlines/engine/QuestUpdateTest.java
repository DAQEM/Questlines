package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link QuestUpdate}'s bookkeeping. The update has no player: nothing here sends or rebuilds anything, which is what
 * {@link QuestUpdate#finish} does with one.
 */
class QuestUpdateTest {

    private final PlayerQuestData data = new PlayerQuestData();

    @Test
    void aFullUpdateResendsTheBookAndRebuildsTheHolder() {
        QuestBook book = book(quest("a").build());
        QuestUpdate full = QuestUpdate.refresh(null, book, data);
        assertTrue(full.resendsBook());
        assertTrue(full.rebuildsActions());
        assertTrue(full.propagates(), "Changes are passed on to other players by default");
        assertFalse(full.reshapesFully());

        QuestUpdate small = new QuestUpdate(null, book, data);
        assertFalse(small.resendsBook());
        assertFalse(small.rebuildsActions());

        QuestUpdate resend = QuestUpdate.resendBook(null, book, data);
        assertTrue(resend.resendsBook());
        assertFalse(resend.rebuildsActions(), "Resending the book leaves the objectives holder");
    }

    @Test
    void aStateChangeResendsTheBookAndRebuildsTheHolder() {
        Quest a = quest("a").build();
        QuestUpdate update = new QuestUpdate(null, book(a), data);
        update.actionsChanged();
        assertFalse(update.resendsBook());
        assertTrue(update.rebuildsActions());

        update.stateChanged(a);
        assertTrue(update.resendsBook());
        assertEquals(Set.of(a.id()), update.changed);
    }

    @Test
    void beforeMutateRemembersOnlyDependentsThatWereAlreadyUnlocked() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").objective("o", 1, false).build();
        Quest needsA = quest("needs_a").requires("a").build();
        Quest needsAOrB = quest("needs_a_or_b").requires("a", "b").any().build();
        QuestBook book = book(a, b, needsA, needsAOrB);
        data.getOrCreate(b.id()).setCompletedAt(1L);

        QuestUpdate update = new QuestUpdate(null, book, data);
        update.beforeMutate(a);
        assertFalse(update.wasUnlockedBefore(needsA.id()), "Locked until a completes");
        assertTrue(update.wasUnlockedBefore(needsAOrB.id()), "Already open through b");

        // The snapshot is taken once: a later change does not overwrite it.
        data.getOrCreate(a.id()).setCompletedAt(2L);
        update.beforeMutate(a);
        assertFalse(update.wasUnlockedBefore(needsA.id()));
    }

    @Test
    void marksEachUnlockOnce() {
        QuestUpdate update = new QuestUpdate(null, book(), data);
        assertTrue(update.markUnlocked(id("a")));
        assertFalse(update.markUnlocked(id("a")));
        assertTrue(update.markUnlocked(id("b")));
    }

    @Test
    void collectsChangedQuestsInOrderWithoutDuplicates() {
        Quest a = quest("a").build();
        Quest b = quest("b").build();
        QuestUpdate update = new QuestUpdate(null, book(a, b), data);
        update.changed(b);
        update.changed(a);
        update.changed(b);
        assertEquals(List.of(b.id(), a.id()), List.copyOf(update.changed));
    }

    @Test
    void queuesNotificationsWithTheQuestsTitle() {
        Quest a = quest("a").build();
        QuestUpdate update = new QuestUpdate(null, book(a), data);
        update.notify(a, ClientboundNotifyPacket.Kind.UNLOCKED);
        ClientboundNotifyPacket custom = new ClientboundNotifyPacket(id("inbox"), ClientboundNotifyPacket.Kind.CLAIMED,
                Component.literal("Inbox"), Optional.empty());
        update.notify(custom);

        assertEquals(2, update.notifications.size());
        ClientboundNotifyPacket first = update.notifications.getFirst();
        assertEquals(a.id(), first.quest());
        assertEquals(ClientboundNotifyPacket.Kind.UNLOCKED, first.kind());
        assertEquals(a.title(), first.title());
        assertEquals(Optional.empty(), first.icon());
        assertEquals(custom, update.notifications.getLast());
    }
}
