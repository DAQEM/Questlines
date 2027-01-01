package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The server's answer to a {@link ServerboundEditorPacket}, or news about the shared draft, with the draft token it
 * belongs to. Separate from the filtered player book: the full draft is only ever sent to authorized editors. Book
 * documents, the catalog, problems, conflicts and templates stay JSON, the format the editor works on.
 */
public record ClientboundEditorPacket(String token, Response response) implements CustomPacketPayload {

    /**
     * Budget for the JSON of one response, in bytes. Knot splits large play packets but caps one message at 8 MiB, so
     * stay below that with room for the other fields.
     */
    public static final int MAX_PAYLOAD = 7 * 1024 * 1024;
    private static final StreamCodec<ByteBuf, String> JSON = ByteBufCodecs.stringUtf8(MAX_PAYLOAD);
    private static final StreamCodec<ByteBuf, List<String>> ARGS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(16));

    /** One editor response. */
    public sealed interface Response permits Access, Opened, Reset, Problems, Changes, Rejected, Presence, Conflicts, Templates,
            Notice, Failed, Published, Closed, Stale, Busy, Denied {
        Kind kind();

        /** The JSON this response carries, empty for none; the server checks it against {@link #MAX_PAYLOAD}. */
        default String json() {
            return "";
        }
    }

    /** Whether the player may open the editor, which shows the editor toggle. The server still checks every request. */
    public record Access(boolean allowed) implements Response {
        static final StreamCodec<ByteBuf, Access> STREAM_CODEC = ByteBufCodecs.BOOL.map(Access::new, Access::allowed);

        @Override
        public Kind kind() {
            return Kind.ACCESS;
        }
    }

    /**
     * The editor opened on the shared draft.
     *
     * @param you     the player's id, to tell its own presence from the other editors'
     * @param session the number of this open, sent back with {@link ServerboundEditorPacket.Close}
     * @param draft   {@code {"catalog": …, "files": {id: document}, "origins": {id: source}, "conflicts": […]}}
     */
    public record Opened(UUID you, int session, String draft) implements Response {
        static final StreamCodec<ByteBuf, Opened> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Opened::you,
                ByteBufCodecs.VAR_INT, Opened::session,
                JSON, Opened::draft,
                Opened::new);

        @Override
        public Kind kind() {
            return Kind.OPENED;
        }

        @Override
        public String json() {
            return draft;
        }
    }

    /** The shared draft was replaced (discarded by another editor, or an import): continue on this one. */
    public record Reset(Opened draft) implements Response {
        static final StreamCodec<ByteBuf, Reset> STREAM_CODEC = Opened.STREAM_CODEC.map(Reset::new, Reset::draft);

        @Override
        public Kind kind() {
            return Kind.RESET;
        }

        @Override
        public String json() {
            return draft.json();
        }
    }

    /** {@code [{"id", "document", "error", "message", "file", "line", "field"}]}: the problems of the draft. */
    public record Problems(String problems) implements Response {
        static final StreamCodec<ByteBuf, Problems> STREAM_CODEC = JSON.map(Problems::new, Problems::problems);

        @Override
        public Kind kind() {
            return Kind.PROBLEMS;
        }

        @Override
        public String json() {
            return problems;
        }
    }

    /**
     * Documents changed in the draft.
     *
     * @param by    the editor that changed them, or empty for changes of the files
     * @param files {@code {id: document or null}}
     */
    public record Changes(String by, String files) implements Response {
        static final StreamCodec<ByteBuf, Changes> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Changes::by,
                JSON, Changes::files,
                Changes::new);

        @Override
        public Kind kind() {
            return Kind.CHANGES;
        }

        @Override
        public String json() {
            return files;
        }
    }

    /**
     * Sent changes that were refused because another editor holds the documents.
     *
     * @param files   {@code {id: draft document}}: the draft's copy of each refused document
     * @param holders the name of the editor holding each refused document
     */
    public record Rejected(String files, Map<Identifier, String> holders) implements Response {
        private static final StreamCodec<ByteBuf, Map<Identifier, String>> HOLDERS =
                ByteBufCodecs.map(HashMap::new, Identifier.STREAM_CODEC, ByteBufCodecs.STRING_UTF8);
        static final StreamCodec<ByteBuf, Rejected> STREAM_CODEC = StreamCodec.composite(
                JSON, Rejected::files,
                HOLDERS, Rejected::holders,
                Rejected::new);

        @Override
        public Kind kind() {
            return Kind.REJECTED;
        }

        @Override
        public String json() {
            return files;
        }
    }

    /**
     * An open editor: its outline colour, the questline it shows and its selection.
     *
     * @param questline the questline the editor shows, empty when it shows none
     */
    public record Editor(UUID id, String name, int color, Optional<Identifier> questline, List<Identifier> selection) {
        static final StreamCodec<ByteBuf, Editor> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Editor::id,
                ByteBufCodecs.STRING_UTF8, Editor::name,
                ByteBufCodecs.INT, Editor::color,
                Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), Editor::questline,
                Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), Editor::selection,
                Editor::new);
    }

    /** Every open editor, and the editor holding each soft-locked quest. */
    public record Presence(List<Editor> editors, Map<Identifier, UUID> locks) implements Response {
        private static final StreamCodec<ByteBuf, Map<Identifier, UUID>> LOCKS =
                ByteBufCodecs.map(HashMap::new, Identifier.STREAM_CODEC, UUIDUtil.STREAM_CODEC);
        static final StreamCodec<ByteBuf, Presence> STREAM_CODEC = StreamCodec.composite(
                Editor.STREAM_CODEC.apply(ByteBufCodecs.list()), Presence::editors,
                LOCKS, Presence::locks,
                Presence::new);

        @Override
        public Kind kind() {
            return Kind.PRESENCE;
        }
    }

    /** {@code [{"id", "base", "mine", "file"}]}: documents changed both in the draft and on disk. */
    public record Conflicts(String conflicts) implements Response {
        static final StreamCodec<ByteBuf, Conflicts> STREAM_CODEC = JSON.map(Conflicts::new, Conflicts::conflicts);

        @Override
        public Kind kind() {
            return Kind.CONFLICTS;
        }

        @Override
        public String json() {
            return conflicts;
        }
    }

    /** {@code [template]}, each with {@code name}, {@code title}, {@code description} and {@code quests}. */
    public record Templates(String templates) implements Response {
        static final StreamCodec<ByteBuf, Templates> STREAM_CODEC = JSON.map(Templates::new, Templates::templates);

        @Override
        public Kind kind() {
            return Kind.TEMPLATES;
        }

        @Override
        public String json() {
            return templates;
        }
    }

    /** A message for the editor: a translation key and its arguments. */
    public record Notice(String key, List<String> args) implements Response {
        static final StreamCodec<ByteBuf, Notice> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256), Notice::key,
                ARGS, Notice::args,
                Notice::new);

        public static Notice of(String key, String... args) {
            return new Notice(key, List.of(args));
        }

        public Component text() {
            return Component.translatable(key, args.toArray());
        }

        @Override
        public Kind kind() {
            return Kind.NOTICE;
        }
    }

    /** A request failed: a translation key and its arguments, shown as an editor error. */
    public record Failed(String key, List<String> args) implements Response {
        static final StreamCodec<ByteBuf, Failed> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256), Failed::key,
                ARGS, Failed::args,
                Failed::new);

        public static Failed of(String key, String... args) {
            return new Failed(key, List.of(args));
        }

        public Component text() {
            return Component.translatable(key, args.toArray());
        }

        @Override
        public Kind kind() {
            return Kind.FAILED;
        }
    }

    /** The draft was published under this backup id. The book reloads right after. */
    public record Published(String backup) implements Response {
        static final StreamCodec<ByteBuf, Published> STREAM_CODEC = ByteBufCodecs.STRING_UTF8.map(Published::new, Published::backup);

        @Override
        public Kind kind() {
            return Kind.PUBLISHED;
        }
    }

    /** The player's editor session ended (it discarded the draft). */
    public record Closed() implements Response {
        static final StreamCodec<ByteBuf, Closed> STREAM_CODEC = StreamCodec.unit(new Closed());

        @Override
        public Kind kind() {
            return Kind.CLOSED;
        }
    }

    /** The request was made on a draft that is no longer open. */
    public record Stale() implements Response {
        static final StreamCodec<ByteBuf, Stale> STREAM_CODEC = StreamCodec.unit(new Stale());

        @Override
        public Kind kind() {
            return Kind.STALE;
        }
    }

    /** The book is (re)loading; try again shortly. */
    public record Busy() implements Response {
        static final StreamCodec<ByteBuf, Busy> STREAM_CODEC = StreamCodec.unit(new Busy());

        @Override
        public Kind kind() {
            return Kind.BUSY;
        }
    }

    /** The player may not use the editor. */
    public record Denied() implements Response {
        static final StreamCodec<ByteBuf, Denied> STREAM_CODEC = StreamCodec.unit(new Denied());

        @Override
        public Kind kind() {
            return Kind.DENIED;
        }
    }

    /** The wire id of each response type. */
    public enum Kind {
        ACCESS,
        OPENED,
        RESET,
        PROBLEMS,
        CHANGES,
        REJECTED,
        PRESENCE,
        CONFLICTS,
        TEMPLATES,
        NOTICE,
        FAILED,
        PUBLISHED,
        CLOSED,
        STALE,
        BUSY,
        DENIED;

        /** Looked up on use, not stored: a record's codec may still be initializing when this enum is. */
        StreamCodec<ByteBuf, ? extends Response> codec() {
            return switch (this) {
                case ACCESS -> Access.STREAM_CODEC;
                case OPENED -> Opened.STREAM_CODEC;
                case RESET -> Reset.STREAM_CODEC;
                case PROBLEMS -> Problems.STREAM_CODEC;
                case CHANGES -> Changes.STREAM_CODEC;
                case REJECTED -> Rejected.STREAM_CODEC;
                case PRESENCE -> Presence.STREAM_CODEC;
                case CONFLICTS -> Conflicts.STREAM_CODEC;
                case TEMPLATES -> Templates.STREAM_CODEC;
                case NOTICE -> Notice.STREAM_CODEC;
                case FAILED -> Failed.STREAM_CODEC;
                case PUBLISHED -> Published.STREAM_CODEC;
                case CLOSED -> Closed.STREAM_CODEC;
                case STALE -> Stale.STREAM_CODEC;
                case BUSY -> Busy.STREAM_CODEC;
                case DENIED -> Denied.STREAM_CODEC;
            };
        }
    }

    public static final StreamCodec<ByteBuf, Response> RESPONSE_CODEC = NetworkCodecs.ofEnum(Kind.class).dispatch(Response::kind, Kind::codec);
    public static final Type<@NotNull ClientboundEditorPacket> TYPE = new Type<>(Questlines.API.getId("editor_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundEditorPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(40), ClientboundEditorPacket::token,
            RESPONSE_CODEC, ClientboundEditorPacket::response,
            ClientboundEditorPacket::new);

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
