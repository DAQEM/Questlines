package com.daqem.questlines.editor;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.book.files.LiveBook;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ClientboundEditorPacket.Response;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket.Request;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Server side of the in-game editor. All editors share one draft of the merged book documents, and the server holds
 * it: every change an editor sends is applied here and forwarded to the other open editors, which also see each other's
 * selections. A quest selected by one editor is soft-locked for the others until they take it over. Players keep
 * seeing the live book until the draft is published. Publishing validates the whole draft, writes the changed
 * documents to {@code config/questlines/book/} with a backup, and reloads. Server thread only.
 *
 * <p>The draft survives reloads and changes made to the book files outside the game: documents the draft did not
 * touch take the new file content, and documents changed on both sides become conflicts the editors resolve
 * ({@link DraftRebase}). While an editor is open the override folder is checked for changes every two seconds.</p>
 *
 * <p>The open editors are kept by {@link EditorSessions}, the draft by {@link SharedDraft}, and drafts are checked by
 * {@link DraftValidation}. Messages: see {@link ServerboundEditorPacket} and {@link ClientboundEditorPacket}.</p>
 */
public final class EditorServer {

    private static @Nullable SharedDraft draft;
    private static final EditorSessions SESSIONS = new EditorSessions();
    private static final BookFolderWatch WATCH = new BookFolderWatch();
    /** The running server, from {@link #started} to {@link #stopped}; editors are looked up on it by UUID. */
    private static @Nullable MinecraftServer server;

    private EditorServer() {
    }

    // ------------------------------------------------------------------ lifecycle

    /** Called when the server starts, after the first book load. */
    public static void started(MinecraftServer running) {
        server = running;
    }

    /** Called after every book load, see {@link LiveBook#listen}. An open draft is rebased onto the new files. */
    public static void loaded(@Nullable BookFiles old, BookFiles files) {
        WATCH.reset();
        if (draft != null && old != null) {
            rebase(old.documents, files.documents);
        }
    }

    /** Called when the server stops: drops the draft and every editor session. */
    public static void stopped() {
        draft = null;
        SESSIONS.clear();
        server = null;
        WATCH.clear();
    }

    /** Server tick: watches the override folder for changes made outside the game while an editor is open. */
    public static void tick(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD || SESSIONS.isEmpty() || draft == null || live() == null || LiveBook.reloading()) {
            return;
        }
        if (WATCH.due()) {
            checkFiles();
        }
    }

    /** Re-reads the book if override files changed since the last load or check. Returns whether the draft moved. */
    public static boolean checkFiles() {
        BookFiles current = live();
        if (current == null || server == null || draft == null || LiveBook.reloading()) {
            return false;
        }
        if (!WATCH.changed()) {
            return false;
        }
        BookFiles fresh = BookLoader.read(server.getResourceManager());
        if (fresh.errors.size() > current.errors.size()) {
            // Probably saved halfway, or a typo: wait for the next save instead of dropping documents from the draft.
            BookProblem problem = fresh.errors.getLast();
            notice("questlines.editor.notice.unreadable", problem.location().isEmpty() ? problem.source().toString() : problem.location());
            return false;
        }
        LiveBook.replace(fresh);
        rebase(current.documents, fresh.documents);
        return true;
    }

    /** Moves the draft from {@code base} to {@code fresh} and tells the open editors what changed. */
    private static void rebase(Map<Identifier, JsonObject> base, Map<Identifier, JsonObject> fresh) {
        SharedDraft current = draft;
        if (current == null) {
            return;
        }
        boolean hadConflicts = !current.conflicts.isEmpty();
        DraftRebase.Result result = current.rebase(base, fresh);
        if (!result.changes().isEmpty()) {
            broadcast(EditorPayloads.changes("", result.changes()), null);
            Questlines.API.LOGGER.info("Book files changed outside the editor: {} document(s) updated in the draft, {} conflict(s)",
                    result.changes().size(), current.conflicts.size());
        }
        if (hadConflicts || !current.conflicts.isEmpty()) {
            broadcast(new ClientboundEditorPacket.Conflicts(current.conflictsJson().toString()), null);
        }
        if (!result.changes().isEmpty()) {
            broadcastProblems(null);
        }
    }

    // ------------------------------------------------------------------ access

    /** Whether the player has the editor open on the shared draft. */
    public static boolean hasDraft(ServerPlayer player) {
        return draft != null && SESSIONS.contains(player.getUUID());
    }

    /** A document of the draft the player has open, or null. For tests and integrations; do not modify the result. */
    public static @Nullable JsonObject draftDocument(ServerPlayer player, Identifier id) {
        SharedDraft current = draft;
        return current == null || !SESSIONS.contains(player.getUUID()) ? null : current.documents.get(id);
    }

    /** {@code name:id|…} of the editors and the quests they hold, for tests. */
    public static String describe() {
        SharedDraft current = draft;
        return SESSIONS.describe() + " conflicts=" + (current == null ? "" : current.describeConflicts());
    }

    public static void disconnected(ServerPlayer player) {
        close(player.getUUID());
    }

    private static void close(UUID player) {
        if (SESSIONS.remove(player)) {
            broadcastPresence();
        }
    }

    /** The files of the loaded book, or null before the first load. */
    private static @Nullable BookFiles live() {
        return LiveBook.files();
    }

    // ------------------------------------------------------------------ messages

    private static @Nullable ServerPlayer player(UUID id) {
        return server == null ? null : server.getPlayerList().getPlayer(id);
    }

    /** Sends to every open editor except {@code except}. */
    private static void broadcast(Response response, @Nullable UUID except) {
        SharedDraft current = draft;
        String token = current == null ? "" : current.token;
        for (UUID id : SESSIONS.ids()) {
            if (id.equals(except)) {
                continue;
            }
            ServerPlayer player = player(id);
            if (player != null) {
                EditorPayloads.send(player, token, response);
            }
        }
    }

    private static void notice(String key, String... args) {
        broadcast(ClientboundEditorPacket.Notice.of(key, args), null);
    }

    private static void broadcastPresence() {
        broadcast(SESSIONS.presence(), null);
    }

    /** Validates the draft as {@code validator}, or as any open editor, and sends the problems to every editor. */
    private static void broadcastProblems(@Nullable ServerPlayer validator) {
        SharedDraft current = draft;
        if (current == null || SESSIONS.isEmpty()) {
            return;
        }
        ServerPlayer player = validator != null ? validator : SESSIONS.ids().stream().map(EditorServer::player)
                .filter(Objects::nonNull).findFirst().orElse(null);
        if (player != null) {
            broadcast(new ClientboundEditorPacket.Problems(problems(player, current).toString()), null);
        }
    }

    private static JsonArray problems(ServerPlayer player, SharedDraft current) {
        return DraftValidation.problems(validate(player, current), live(), current.documents);
    }

    private static QuestBook validate(ServerPlayer player, SharedDraft current) {
        return DraftValidation.validate(player.registryAccess(), live(), current.documents);
    }

    // ------------------------------------------------------------------ requests

    public static void handle(ServerPlayer player, ServerboundEditorPacket packet) {
        handle(player, packet, false);
    }

    /**
     * Handles a request as if {@code player}'s client sent it with the current draft token. For tests; with
     * {@code echo} the player's own editor also receives its own changes.
     */
    public static void simulate(ServerPlayer player, Request request) {
        SharedDraft current = draft;
        handle(player, new ServerboundEditorPacket(current == null ? "" : current.token, request), true);
    }

    private static void handle(ServerPlayer player, ServerboundEditorPacket packet, boolean echo) {
        if (!QuestlinesPermissions.canEdit(player)) {
            close(player.getUUID());
            EditorPayloads.send(player, "", new ClientboundEditorPacket.Denied());
            return;
        }
        Request request = packet.request();
        try {
            if (live() == null) {
                EditorPayloads.send(player, "", new ClientboundEditorPacket.Busy());
                return;
            }
            switch (request) {
                case ServerboundEditorPacket.Open ignored -> {
                    if (LiveBook.reloading()) {
                        EditorPayloads.send(player, "", new ClientboundEditorPacket.Busy());
                    } else {
                        open(player);
                    }
                }
                case ServerboundEditorPacket.DraftRequest draftRequest -> {
                    SharedDraft current = draft;
                    EditorSessions.Session session = SESSIONS.get(player.getUUID());
                    if (current == null || session == null || !current.token.equals(packet.token())) {
                        if (!(draftRequest instanceof ServerboundEditorPacket.Close)) {
                            EditorPayloads.send(player, "", new ClientboundEditorPacket.Stale());
                        }
                        return;
                    }
                    dispatch(player, session, current, draftRequest, echo);
                }
            }
        } catch (BookFilesException e) {
            EditorPayloads.send(player, packet.token(), new ClientboundEditorPacket.Failed(e.key(), e.args()));
        } catch (Exception e) {
            Questlines.API.LOGGER.warn("Editor request {} from {} failed", request.kind(), player.getScoreboardName(), e);
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            EditorPayloads.send(player, packet.token(), ClientboundEditorPacket.Failed.of("questlines.editor.error.failed", message));
        }
    }

    /** Runs a request of an editor that has the current draft open. */
    private static void dispatch(ServerPlayer player, EditorSessions.Session session, SharedDraft current,
                                 ServerboundEditorPacket.DraftRequest request, boolean echo) throws IOException {
        switch (request) {
            case ServerboundEditorPacket.Close close -> {
                // A close from a screen that was replaced by a newer open of the same player is ignored.
                if (close.session() == session.serial) {
                    close(player.getUUID());
                }
            }
            case ServerboundEditorPacket.Discard ignored -> discard(player, current);
            case ServerboundEditorPacket.Changes changes -> applyChanges(player, current, JsonParser.parseString(changes.changes()).getAsJsonObject(), echo);
            case ServerboundEditorPacket.Validate ignored ->
                    EditorPayloads.send(player, current.token, new ClientboundEditorPacket.Problems(problems(player, current).toString()));
            case ServerboundEditorPacket.Publish ignored -> publish(player, current);
            case ServerboundEditorPacket.Select select -> {
                SESSIONS.select(session, select);
                broadcastPresence();
            }
            case ServerboundEditorPacket.TakeOver takeOver -> takeOver(session, takeOver.quests());
            case ServerboundEditorPacket.Resolve resolve -> resolve(current, resolve);
            case ServerboundEditorPacket.ListTemplates ignored -> TemplateRequests.list(player, current.token);
            case ServerboundEditorPacket.SaveTemplate save -> TemplateRequests.save(player, current.token, save);
            case ServerboundEditorPacket.DeleteTemplate delete -> TemplateRequests.delete(player, current.token, delete.name());
        }
    }

    private static void open(ServerPlayer player) {
        if (draft == null) {
            draft = SharedDraft.of(live().documents);
        }
        SESSIONS.open(player);
        EditorPayloads.send(player, draft.token, opened(draft, player.getUUID()));
        broadcastPresence();
        // Catch up with file changes made while nobody had the editor open.
        checkFiles();
    }

    private static ClientboundEditorPacket.Opened opened(SharedDraft draft, UUID player) {
        EditorSessions.Session session = SESSIONS.get(player);
        return EditorPayloads.open(draft, live(), player, session == null ? 0 : session.serial);
    }

    /** Applies sparse document changes to the draft. Documents held by another editor are refused and sent back. */
    private static void applyChanges(ServerPlayer player, SharedDraft current, JsonObject changes, boolean echo) {
        List<Identifier> ids = SharedDraft.documentIds(changes);
        SharedDraft.ApplyResult result = current.applyChanges(changes, ids, SESSIONS.heldByOthers(player.getUUID(), ids), SESSIONS::holderName);
        if (!result.refused().isEmpty()) {
            EditorPayloads.send(player, current.token, EditorPayloads.rejected(result.refused(), result.holders()));
        }
        if (!result.applied().isEmpty()) {
            broadcast(EditorPayloads.changes(player.getScoreboardName(), result.applied()), echo ? null : player.getUUID());
        }
        broadcastProblems(player);
    }

    /** Takes quests over from their holders, who each get a notice of what they lost. */
    private static void takeOver(EditorSessions.Session session, List<Identifier> wanted) {
        SESSIONS.takeOver(session, wanted).forEach((owner, quests) -> {
            ServerPlayer player = player(owner);
            SharedDraft current = draft;
            if (player != null && current != null) {
                EditorPayloads.send(player, current.token,
                        ClientboundEditorPacket.Notice.of("questlines.editor.notice.taken_over", session.name, String.join(", ", quests)));
            }
        });
        broadcastPresence();
    }

    /** Settles a conflict: keeping {@code mine} leaves the draft as it is, otherwise the file's version replaces it. */
    private static void resolve(SharedDraft current, ServerboundEditorPacket.Resolve resolve) {
        Identifier id = resolve.document();
        DraftRebase.Conflict conflict = current.conflicts.remove(id);
        if (conflict == null) {
            return;
        }
        if (!resolve.keepMine()) {
            JsonObject changes = new JsonObject();
            changes.add(id.toString(), DraftRebase.resolve(conflict, false));
            current.apply(changes);
            broadcast(EditorPayloads.changes("", changes), null);
            broadcastProblems(null);
        }
        broadcast(new ClientboundEditorPacket.Conflicts(current.conflictsJson().toString()), null);
    }

    // ------------------------------------------------------------------ publishing

    private static void publish(ServerPlayer player, SharedDraft current) throws IOException {
        if (LiveBook.reloading()) {
            EditorPayloads.send(player, "", new ClientboundEditorPacket.Busy());
            return;
        }
        // Files changed on disk since the last check would make the write fail; rebase first.
        checkFiles();
        if (!current.conflicts.isEmpty()) {
            EditorPayloads.send(player, current.token, ClientboundEditorPacket.Failed.of("questlines.editor.error.conflicts"));
            return;
        }
        QuestBook book = validate(player, current);
        if (book.problems().stream().anyMatch(BookProblem::error)) {
            EditorPayloads.send(player, current.token,
                    new ClientboundEditorPacket.Problems(DraftValidation.problems(book, live(), current.documents).toString()));
            return;
        }
        String backup = live().publish(current.documents);
        SESSIONS.remove(player.getUUID());
        if (SESSIONS.isEmpty()) {
            // Nobody else is editing: the published files are the new starting point.
            draft = null;
        }
        Questlines.API.LOGGER.info("{} published the quest book (backup {})", player.getScoreboardName(), backup);
        EditorPayloads.send(player, current.token, new ClientboundEditorPacket.Published(backup));
        notice("questlines.editor.notice.published", player.getScoreboardName());
        broadcastPresence();
        LiveBook.reload(player.level().getServer());
    }

    /**
     * The outcome of {@link #publishImport}: the error problems of the imported namespace (located in their files when
     * possible) and the backup id, which is null when nothing was written.
     */
    public record ImportPublish(List<BookProblem> problems, @Nullable String backup) {
    }

    /**
     * Validates and publishes an imported book the same way the editor publishes a draft: the live documents with
     * {@code replaced} removed and {@code documents} added are parsed as a whole; when the imported namespace has no
     * errors the changed documents and {@code files} (lang files, null deletes) are written with one backup and the
     * book reloads. New documents are written as YAML. With {@code dryRun} nothing is written.
     *
     * @throws BookFilesException when the book is reloading, has unreadable files, or the files changed on disk
     * @throws IOException when writing the files fails
     */
    public static ImportPublish publishImport(MinecraftServer server, String namespace, Collection<Identifier> replaced,
                                              Map<Identifier, JsonObject> documents, Map<String, String> files,
                                              boolean dryRun) throws IOException {
        BookFiles current = live();
        if (current == null || LiveBook.reloading()) {
            throw new BookFilesException("questlines.editor.busy", "The quest book is reloading, try again in a moment");
        }
        Map<Identifier, JsonObject> draft = SharedDraft.copy(current.documents);
        replaced.forEach(draft::remove);
        documents.forEach((id, document) -> draft.put(id, document.deepCopy()));
        QuestBook book = DraftValidation.parse(server.registryAccess(), current, draft);
        List<BookProblem> errors = book.problems().stream()
                .filter(problem -> problem.error() && problem.source().getNamespace().equals(namespace))
                .toList();
        if (dryRun || !errors.isEmpty()) {
            return new ImportPublish(errors, null);
        }
        String backup = current.publish(draft, files, ".yaml");
        restartDrafts("questlines.editor.notice.imported", namespace);
        Questlines.API.LOGGER.info("Imported a quest book into namespace {} (backup {})", namespace, backup);
        LiveBook.reload(server);
        return new ImportPublish(errors, backup);
    }

    /** Closes the player's editor without publishing; the other editors continue on a fresh copy of the live book. */
    private static void discard(ServerPlayer player, SharedDraft current) {
        if (LiveBook.reloading()) {
            EditorPayloads.send(player, "", new ClientboundEditorPacket.Busy());
            return;
        }
        SESSIONS.remove(player.getUUID());
        EditorPayloads.send(player, current.token, new ClientboundEditorPacket.Closed());
        restartDrafts("questlines.editor.notice.discarded", player.getScoreboardName());
    }

    /**
     * Starts every open editor on a fresh copy of the live book, for a discarded draft or changes written outside the
     * shared draft (an import). Without this a later editor publish would write the draft without the new files.
     */
    private static void restartDrafts(String notice, String argument) {
        if (SESSIONS.isEmpty()) {
            draft = null;
            return;
        }
        SharedDraft fresh = SharedDraft.of(live().documents);
        draft = fresh;
        for (UUID id : SESSIONS.ids()) {
            ServerPlayer other = player(id);
            if (other != null) {
                EditorPayloads.send(other, fresh.token, new ClientboundEditorPacket.Reset(opened(fresh, id)));
                EditorPayloads.send(other, fresh.token, ClientboundEditorPacket.Notice.of(notice, argument));
            }
        }
        broadcastPresence();
    }
}
