package com.daqem.questlines.network.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** One row of a team or server quest's leaderboard: a contributor's place, name and share of this round. */
public record ContributorView(int rank, String name, int amount, boolean self) {

    public static final StreamCodec<RegistryFriendlyByteBuf, ContributorView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ContributorView::rank,
            ByteBufCodecs.STRING_UTF8, ContributorView::name,
            ByteBufCodecs.VAR_INT, ContributorView::amount,
            ByteBufCodecs.BOOL, ContributorView::self,
            ContributorView::new
    );
}
