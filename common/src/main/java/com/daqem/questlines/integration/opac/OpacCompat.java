package com.daqem.questlines.integration.opac;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.TeamProvider;
import com.daqem.questlines.team.Teams;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/**
 * Team provider for Open Parties and Claims, registered as {@code opac} only when the mod is installed. A player's team
 * is their OPAC party, so team quests are shared by everyone in it. OPAC keeps all parties loaded, so the provider also
 * answers for offline players (the admin view).
 *
 * <p>The provider calls OPAC's public server API ({@code OpenPACServerAPI.get(server).getPartyManager()
 * .getPartyByMember(uuid).getId()}) through method handles, so Questlines needs no OPAC jar to build or run.
 */
public final class OpacCompat {

    public static final String MOD_ID = "openpartiesandclaims";
    public static final String PROVIDER = "opac";

    private static final String API_CLASS = "xaero.pac.common.server.api.OpenPACServerAPI";
    private static final String MANAGER_CLASS = "xaero.pac.common.server.parties.party.api.IPartyManagerAPI";
    private static final String PARTY_CLASS = "xaero.pac.common.server.parties.party.api.IServerPartyAPI";

    private static MethodHandle get;
    private static MethodHandle partyManager;
    private static MethodHandle partyByMember;
    private static MethodHandle partyId;
    private static boolean failed;

    private OpacCompat() {
    }

    public static void init() {
        if (!Platform.INFO.isModLoaded(MOD_ID)) {
            return;
        }
        try {
            ClassLoader loader = OpacCompat.class.getClassLoader();
            Class<?> api = Class.forName(API_CLASS, false, loader);
            Class<?> manager = Class.forName(MANAGER_CLASS, false, loader);
            Class<?> party = Class.forName(PARTY_CLASS, false, loader);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            get = lookup.findStatic(api, "get", MethodType.methodType(api, MinecraftServer.class));
            partyManager = lookup.findVirtual(api, "getPartyManager", MethodType.methodType(manager));
            partyByMember = lookup.findVirtual(manager, "getPartyByMember", MethodType.methodType(party, UUID.class));
            partyId = lookup.findVirtual(party, "getId", MethodType.methodType(UUID.class));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Open Parties and Claims is installed, but its party API could not be found; "
                    + "the opac team provider is off", e);
            return;
        }
        Teams.register(PROVIDER, new TeamProvider() {
            @Override
            public @Nullable String team(ServerPlayer player) {
                return OpacCompat.team(player.level().getServer(), player.getUUID());
            }

            @Override
            public Lookup offlineTeam(MinecraftServer server, NameAndId player) {
                // OPAC keeps every party loaded, so members are found while offline too.
                return failed ? Lookup.UNKNOWN : Lookup.of(OpacCompat.team(server, player.id()));
            }
        });
        Questlines.API.LOGGER.info("Registered the Open Parties and Claims team provider");
    }

    private static @Nullable String team(@Nullable MinecraftServer server, UUID player) {
        if (failed || server == null) {
            return null;
        }
        try {
            Object api = get.invoke(server);
            Object manager = partyManager.invoke(api);
            if (manager == null) {
                return null;
            }
            Object party = partyByMember.invoke(manager, player);
            return party == null ? null : partyId.invoke(party).toString();
        } catch (Throwable e) {
            failed = true;
            Questlines.API.LOGGER.warn("Failed to read a player's Open Parties and Claims party; "
                    + "the opac team provider is off until restart", e);
            return null;
        }
    }
}
