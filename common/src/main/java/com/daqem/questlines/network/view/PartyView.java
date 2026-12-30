package com.daqem.questlines.network.view;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What the party screen shows: the player's party, players they can invite, an open invite with a preview of what
 * joining changes, a preview of what leaving changes, the merge policies, and the result of the last action.
 *
 * @param partiesUsed whether the built-in parties decide teams for team quests under the server config
 * @param team        the player's current team from any provider, or empty
 */
public record PartyView(boolean partiesUsed, String team, List<Member> members, List<Member> invitable,
                        Optional<Invite> invite, List<Change> leavePreview, String joinPolicy, String leavePolicy,
                        Optional<Component> status) {

    public record Member(UUID id, String name, boolean owner, boolean online) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Member> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Member::id,
                ByteBufCodecs.STRING_UTF8, Member::name,
                ByteBufCodecs.BOOL, Member::owner,
                ByteBufCodecs.BOOL, Member::online,
                Member::new
        );
    }

    /** A team quest that changes for the player: its title and the player's view of it before and after. */
    public record Change(Component quest, Component before, Component after) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Change> STREAM_CODEC = StreamCodec.composite(
                ViewCodecs.TEXT, Change::quest,
                ViewCodecs.TEXT, Change::before,
                ViewCodecs.TEXT, Change::after,
                Change::new
        );
    }

    /** An open invite: who leads the party, how big it is, and what joining it changes. */
    public record Invite(String owner, int size, List<Change> preview) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Invite> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Invite::owner,
                ByteBufCodecs.VAR_INT, Invite::size,
                Change.STREAM_CODEC.apply(ByteBufCodecs.list()), Invite::preview,
                Invite::new
        );
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, PartyView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PartyView::partiesUsed,
            ByteBufCodecs.STRING_UTF8, PartyView::team,
            Member.STREAM_CODEC.apply(ByteBufCodecs.list()), PartyView::members,
            Member.STREAM_CODEC.apply(ByteBufCodecs.list()), PartyView::invitable,
            Invite.STREAM_CODEC.apply(ByteBufCodecs::optional), PartyView::invite,
            Change.STREAM_CODEC.apply(ByteBufCodecs.list()), PartyView::leavePreview,
            ByteBufCodecs.STRING_UTF8, PartyView::joinPolicy,
            ByteBufCodecs.STRING_UTF8, PartyView::leavePolicy,
            ViewCodecs.TEXT.apply(ByteBufCodecs::optional), PartyView::status,
            PartyView::new
    );

    public boolean inParty() {
        return !members.isEmpty();
    }
}
