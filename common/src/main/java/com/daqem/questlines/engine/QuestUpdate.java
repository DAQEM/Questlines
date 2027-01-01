package com.daqem.questlines.engine;

import com.daqem.knot.Knot;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.integration.itemrestrictions.ItemRestrictionsCompat;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.network.ClientboundProgressPacket;
import com.daqem.questlines.network.ClientboundSyncBookPacket;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Collects the changes of one mutation and, when finished, sends the player the smallest sync that brings their
 * client up to date: the whole book when its shape changed, otherwise just the progress of the changed quests.
 */
final class QuestUpdate {

    /** The shape of the book last sent to each player, and the book it was built from. */
    private static final Map<UUID, SentShape> SENT_SHAPES = new HashMap<>();

    final ServerPlayer player;
    final QuestBook book;
    final PlayerQuestData data;
    /** Quests whose progress this update changed; package-private for tests. */
    final Set<Identifier> changed = new LinkedHashSet<>();
    private final Set<Identifier> unlocked = new LinkedHashSet<>();
    private final Set<Identifier> snapshotted = new LinkedHashSet<>();
    private final Set<Identifier> unlockedBefore = new LinkedHashSet<>();
    /** Notifications sent when the update finishes; package-private for tests. */
    final Deque<ClientboundNotifyPacket> notifications = new ArrayDeque<>();
    /** Whether a quest changed state, so the whole book is resent (see {@link #stateChanged()}). */
    private boolean statesChanged;
    /** Whether the Arc actions the player listens for may differ, so the objectives holder is rebuilt. */
    private boolean actionsChanged;
    /** Whether other players sharing a changed quest are told about it. Off for updates that only pass it on. */
    private boolean propagate = true;
    /**
     * Whether the book's shape must be rebuilt from scratch even when no quest changed state. Without it, an update
     * that only changed objective counts re-checks just the changed quests (see {@link BookViews#reshape}).
     */
    private boolean reshapeFully;

    /** An update that sends only what its changes need. */
    QuestUpdate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        this.player = player;
        this.book = book;
        this.data = data;
    }

    /** An update that sends the whole book and rebuilds the objectives holder: a full refresh. */
    static QuestUpdate refresh(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        QuestUpdate update = new QuestUpdate(player, book, data);
        update.stateChanged();
        return update;
    }

    /** An update that sends the whole book but leaves the objectives holder, for changes outside quest progress. */
    static QuestUpdate resendBook(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        QuestUpdate update = new QuestUpdate(player, book, data);
        update.statesChanged = true;
        return update;
    }

    /** Forgets the book last sent to a player, so their next update sends it whole. */
    static void forgetShape(UUID player) {
        SENT_SHAPES.remove(player);
    }

    static void clearShapes() {
        SENT_SHAPES.clear();
    }

    /** Records which dependents of {@code quest} were already unlocked before {@code quest}'s progress changes. */
    void beforeMutate(Quest quest) {
        for (Identifier depId : book.dependentsAffectedBy(quest)) {
            if (snapshotted.add(depId)) {
                Quest dep = book.quest(depId);
                if (dep != null && QuestStates.isUnlocked(book, data, dep)) {
                    unlockedBefore.add(depId);
                }
            }
        }
    }

    /** Whether the quest was unlocked before this update changed what it depends on (see {@link #beforeMutate}). */
    boolean wasUnlockedBefore(Identifier id) {
        return unlockedBefore.contains(id);
    }

    /** Records that this update unlocked the quest. Returns false if it already did. */
    boolean markUnlocked(Identifier id) {
        return unlocked.add(id);
    }

    /** The quest's progress changed; its progress is sent unless the whole book is. */
    void changed(Quest quest) {
        changed.add(quest.id());
    }

    /**
     * A quest changed state (unlocked, locked, accepted, completed, failed or restarted): the whole book is resent,
     * since what the player sees can change anywhere, and the objectives holder is rebuilt.
     */
    void stateChanged() {
        statesChanged = true;
        actionsChanged = true;
    }

    /** {@link #changed} and {@link #stateChanged()} for one quest. */
    void stateChanged(Quest quest) {
        changed(quest);
        stateChanged();
    }

    /** The Arc actions the player listens for may differ, for example because an event objective finished. */
    void actionsChanged() {
        actionsChanged = true;
    }

    /**
     * The changed quests may change which other quests the player sees without any quest changing state, for example
     * after a count was lowered or a teammate made the change: the book's shape is rebuilt from scratch.
     */
    void reshapeFully() {
        reshapeFully = true;
    }

    /** This update passes on another player's change, so it is not passed on again. */
    void relayed() {
        propagate = false;
    }

    /** Whether the update sends the whole book. */
    boolean resendsBook() {
        return statesChanged;
    }

    /** Whether the update rebuilds the player's objectives holder. */
    boolean rebuildsActions() {
        return actionsChanged;
    }

    /** Whether the update rebuilds the book's shape from scratch, see {@link #reshapeFully()}. */
    boolean reshapesFully() {
        return reshapeFully;
    }

    /** Whether the update tells other players who share a changed quest. */
    boolean propagates() {
        return propagate;
    }

    void notify(Quest quest, ClientboundNotifyPacket.Kind kind) {
        notify(new ClientboundNotifyPacket(quest.id(), kind, quest.title(), Optional.ofNullable(quest.displayIcon())));
    }

    void notify(ClientboundNotifyPacket notification) {
        notifications.add(notification);
    }

    void finish() {
        propagateShared();
        if (actionsChanged) {
            ArcHolderSync.rebuild(player);
        }
        if (player.connection == null) {
            return;
        }
        sendChanges();
        for (ClientboundNotifyPacket notification : notifications) {
            Knot.NETWORKING.sendToPlayer(player, notification);
        }
    }

    /** Passes the change on to the players who share the widest scoped quest that changed. */
    private void propagateShared() {
        ProgressScope widest = ProgressScope.PLAYER;
        for (Identifier id : changed) {
            Quest quest = book.quest(id);
            if (quest != null && quest.scope().ordinal() > widest.ordinal()) {
                widest = quest.scope();
            }
        }
        if (widest.isShared() && propagate) {
            SharedSync.notifySharers(player, widest == ProgressScope.SERVER, statesChanged || actionsChanged, changed);
        }
    }

    private void sendChanges() {
        if (!statesChanged && changed.isEmpty()) {
            return;
        }
        SentShape sent = SENT_SHAPES.get(player.getUUID());
        BookViews.Shape previous = sent != null && sent.book() == book ? sent.shape() : null;
        // No quest changed state, so only the changed quests' own objectives can have changed the shape.
        BookViews.Shape shape = previous != null && !statesChanged && !reshapeFully
                ? BookViews.reshape(previous, book, data, changed)
                : BookViews.shape(book, data);
        if (statesChanged || shape != previous && !shape.equals(previous)) {
            sendBook(shape);
        } else {
            sendProgress(shape);
        }
    }

    private void sendBook(BookViews.Shape shape) {
        SENT_SHAPES.put(player.getUUID(), new SentShape(book, shape));
        Knot.NETWORKING.sendToPlayer(player, new ClientboundSyncBookPacket(BookViews.build(book, data, shape, player)));
        if (statesChanged) {
            // Tells the client whether to show the editor toggle. The server still checks every editor request.
            Knot.NETWORKING.sendToPlayer(player,
                    new ClientboundEditorPacket("", new ClientboundEditorPacket.Access(QuestlinesPermissions.canEdit(player))));
        }
        ItemRestrictionsCompat.syncTo(player);
    }

    /** Sends the progress of the changed quests that the player can see in {@code shape}. */
    private void sendProgress(BookViews.Shape shape) {
        List<QuestProgressView> views = new ArrayList<>();
        for (Identifier id : changed) {
            Quest quest = book.quest(id);
            if (quest != null && shape.visible().contains(id)) {
                views.add(BookViews.progressView(book, data, quest, player));
            }
        }
        if (!views.isEmpty()) {
            Knot.NETWORKING.sendToPlayer(player, new ClientboundProgressPacket(views));
        }
    }

    private record SentShape(QuestBook book, BookViews.Shape shape) {
    }
}
