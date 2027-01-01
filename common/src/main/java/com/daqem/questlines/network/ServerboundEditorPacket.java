package com.daqem.questlines.network;

import com.daqem.knot.Knot;
import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.editor.EditorServer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;

/**
 * An editor request and the draft token it was made on. The server checks the {@code questlines.editor} permission
 * on every request and the token on every {@link DraftRequest}; see {@link EditorServer}. The server answers with
 * {@link ClientboundEditorPacket}s. Large requests are split by Knot.
 */
public record ServerboundEditorPacket(String token, Request request) implements CustomPacketPayload {

    /** Upper bound for document changes and saved templates, in characters. */
    public static final int MAX_PAYLOAD = 2 * 1024 * 1024;
    /** Upper bound for the quests of one selection or take-over. */
    public static final int MAX_QUESTS = 65536;
    private static final StreamCodec<ByteBuf, List<Identifier>> QUESTS = Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_QUESTS));

    /** One editor request. */
    public sealed interface Request permits Open, DraftRequest {
        Kind kind();
    }

    /** A request on the open shared draft: only valid with the draft's current token. */
    public sealed interface DraftRequest extends Request
            permits Close, Changes, Validate, Publish, Discard, Select, TakeOver, Resolve, ListTemplates, SaveTemplate, DeleteTemplate {
    }

    /** Opens the editor on the shared draft, which is started when nobody has it open. Needs no token. */
    public record Open() implements Request {
        static final StreamCodec<ByteBuf, Open> STREAM_CODEC = StreamCodec.unit(new Open());

        @Override
        public Kind kind() {
            return Kind.OPEN;
        }
    }

    /** The editor screen with this session number closed; the draft stays. A close of an older session is ignored. */
    public record Close(int session) implements DraftRequest {
        static final StreamCodec<ByteBuf, Close> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(Close::new, Close::session);

        @Override
        public Kind kind() {
            return Kind.CLOSE;
        }
    }

    /** Sparse draft changes: a JSON object of document id to the new document, or null to delete it. */
    public record Changes(String changes) implements DraftRequest {
        static final StreamCodec<ByteBuf, Changes> STREAM_CODEC = ByteBufCodecs.stringUtf8(MAX_PAYLOAD).map(Changes::new, Changes::changes);

        @Override
        public Kind kind() {
            return Kind.CHANGES;
        }
    }

    /** Asks for the problems of the draft. */
    public record Validate() implements DraftRequest {
        static final StreamCodec<ByteBuf, Validate> STREAM_CODEC = StreamCodec.unit(new Validate());

        @Override
        public Kind kind() {
            return Kind.VALIDATE;
        }
    }

    /** Writes the draft to the book files and reloads. */
    public record Publish() implements DraftRequest {
        static final StreamCodec<ByteBuf, Publish> STREAM_CODEC = StreamCodec.unit(new Publish());

        @Override
        public Kind kind() {
            return Kind.PUBLISH;
        }
    }

    /** Throws the shared draft away; the other editors continue on a fresh copy of the live book. */
    public record Discard() implements DraftRequest {
        static final StreamCodec<ByteBuf, Discard> STREAM_CODEC = StreamCodec.unit(new Discard());

        @Override
        public Kind kind() {
            return Kind.DISCARD;
        }
    }

    /** The questline the editor shows and its selected quests, which are soft-locked for the other editors. */
    public record Select(Optional<Identifier> questline, List<Identifier> selection) implements DraftRequest {
        static final StreamCodec<ByteBuf, Select> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), Select::questline,
                QUESTS, Select::selection,
                Select::new);

        @Override
        public Kind kind() {
            return Kind.SELECT;
        }
    }

    /** Takes the locks of these quests from the editors holding them. */
    public record TakeOver(List<Identifier> quests) implements DraftRequest {
        static final StreamCodec<ByteBuf, TakeOver> STREAM_CODEC = QUESTS.map(TakeOver::new, TakeOver::quests);

        @Override
        public Kind kind() {
            return Kind.TAKE_OVER;
        }
    }

    /** Settles a conflict with the files: keep the draft's version, or take the file's. */
    public record Resolve(Identifier document, boolean keepMine) implements DraftRequest {
        static final StreamCodec<ByteBuf, Resolve> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Resolve::document,
                ByteBufCodecs.BOOL, Resolve::keepMine,
                Resolve::new);

        @Override
        public Kind kind() {
            return Kind.RESOLVE;
        }
    }

    /** Asks for the quest templates. */
    public record ListTemplates() implements DraftRequest {
        static final StreamCodec<ByteBuf, ListTemplates> STREAM_CODEC = StreamCodec.unit(new ListTemplates());

        @Override
        public Kind kind() {
            return Kind.LIST_TEMPLATES;
        }
    }

    /** Saves a quest template under a file name; {@code template} is the template document as JSON. */
    public record SaveTemplate(String name, String template) implements DraftRequest {
        static final StreamCodec<ByteBuf, SaveTemplate> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256), SaveTemplate::name,
                ByteBufCodecs.stringUtf8(MAX_PAYLOAD), SaveTemplate::template,
                SaveTemplate::new);

        @Override
        public Kind kind() {
            return Kind.SAVE_TEMPLATE;
        }
    }

    /** Deletes the quest template with this name. */
    public record DeleteTemplate(String name) implements DraftRequest {
        static final StreamCodec<ByteBuf, DeleteTemplate> STREAM_CODEC = ByteBufCodecs.stringUtf8(256).map(DeleteTemplate::new, DeleteTemplate::name);

        @Override
        public Kind kind() {
            return Kind.DELETE_TEMPLATE;
        }
    }

    /** The wire id of each request type. */
    public enum Kind {
        OPEN,
        CLOSE,
        CHANGES,
        VALIDATE,
        PUBLISH,
        DISCARD,
        SELECT,
        TAKE_OVER,
        RESOLVE,
        LIST_TEMPLATES,
        SAVE_TEMPLATE,
        DELETE_TEMPLATE;

        /** Looked up on use, not stored: a record's codec may still be initializing when this enum is. */
        StreamCodec<ByteBuf, ? extends Request> codec() {
            return switch (this) {
                case OPEN -> Open.STREAM_CODEC;
                case CLOSE -> Close.STREAM_CODEC;
                case CHANGES -> Changes.STREAM_CODEC;
                case VALIDATE -> Validate.STREAM_CODEC;
                case PUBLISH -> Publish.STREAM_CODEC;
                case DISCARD -> Discard.STREAM_CODEC;
                case SELECT -> Select.STREAM_CODEC;
                case TAKE_OVER -> TakeOver.STREAM_CODEC;
                case RESOLVE -> Resolve.STREAM_CODEC;
                case LIST_TEMPLATES -> ListTemplates.STREAM_CODEC;
                case SAVE_TEMPLATE -> SaveTemplate.STREAM_CODEC;
                case DELETE_TEMPLATE -> DeleteTemplate.STREAM_CODEC;
            };
        }
    }

    public static final StreamCodec<ByteBuf, Request> REQUEST_CODEC = NetworkCodecs.ofEnum(Kind.class).dispatch(Request::kind, Kind::codec);
    public static final Type<@NotNull ServerboundEditorPacket> TYPE = new Type<>(Questlines.API.getId("editor_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundEditorPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(40), ServerboundEditorPacket::token,
            REQUEST_CODEC, ServerboundEditorPacket::request,
            ServerboundEditorPacket::new);

    public static void send(String token, Request request) {
        Knot.NETWORKING.sendToServer(new ServerboundEditorPacket(token, request));
    }

    public static void open() {
        send("", new Open());
    }

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundEditorPacket packet, ServerboundContext context) {
        EditorServer.handle(context.player(), packet);
    }
}
