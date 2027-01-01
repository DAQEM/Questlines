package com.daqem.questlines.api;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.config.QuestlinesServerConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;

import java.util.List;

/**
 * Every Questlines permission node, checked through Knot's permission service. A permission mod (LuckPerms, the
 * Fabric permissions API, NeoForge's permission API) decides on the full node, {@code questlines.<suffix>}; without
 * one the fallback operator level applies.
 *
 * <p>Use these constants instead of literal node strings, so commands, packets, barriers and documentation agree.
 */
public final class QuestlinesPermissions {

    /** A node below {@code questlines.} with its fallback operator level. */
    public record Node(String suffix, PermissionLevel fallback) {

        /** The full node as permission mods see it, e.g. {@code questlines.command.progress}. */
        public String node() {
            return Questlines.MOD_ID + "." + suffix;
        }

        /** A command requirement for {@code .requires(...)}. */
        public <T extends PermissionSetSupplier> PermissionProviderCheck<T> require() {
            return Questlines.API.requirePermission(suffix, fallback);
        }

        public boolean check(ServerPlayer player) {
            return Knot.PERMISSIONS.check(player, node(), fallback);
        }

        public boolean check(CommandSourceStack source) {
            return Knot.PERMISSIONS.check(source, node(), fallback);
        }
    }

    // ----------------------------------------------------------------- players

    /** {@code /questlines open} and {@code /questlines hud}. */
    public static final Node OPEN = new Node("command.open", PermissionLevel.ALL);
    /** {@code /questlines share <quest>}. */
    public static final Node SHARE = new Node("command.share", PermissionLevel.ALL);

    // ----------------------------------------------------------------- parties

    public static final Node PARTY_CREATE = new Node("party.create", PermissionLevel.ALL);
    public static final Node PARTY_INVITE = new Node("party.invite", PermissionLevel.ALL);
    public static final Node PARTY_JOIN = new Node("party.join", PermissionLevel.ALL);
    public static final Node PARTY_LEAVE = new Node("party.leave", PermissionLevel.ALL);
    public static final Node PARTY_LIST = new Node("party.list", PermissionLevel.ALL);
    /** {@code /questlines party remove <player>}: takes any player out of their party. */
    public static final Node PARTY_ADMIN = new Node("party.admin", PermissionLevel.GAMEMASTERS);

    // ------------------------------------------------------------------ admins

    /** The in-game editor and its packets. Owner level, since editors can author command rewards. */
    public static final Node EDITOR = new Node("editor", PermissionLevel.OWNERS);
    /** {@code /questlines backup list|restore}: replaces book files on disk. */
    public static final Node BACKUP = new Node("command.backup", PermissionLevel.OWNERS);
    public static final Node RELOAD = new Node("command.reload", PermissionLevel.GAMEMASTERS);
    /** {@code /questlines problems} and {@code /questlines validate}. */
    public static final Node VALIDATE = new Node("command.validate", PermissionLevel.GAMEMASTERS);
    public static final Node EXPORT = new Node("command.export", PermissionLevel.GAMEMASTERS);
    /** {@code /questlines import}: writes book files converted from another quest mod. Owner level, like the editor. */
    public static final Node IMPORT = new Node("command.import", PermissionLevel.OWNERS);
    public static final Node PROGRESS = new Node("command.progress", PermissionLevel.GAMEMASTERS);
    public static final Node REWARDS = new Node("command.rewards", PermissionLevel.GAMEMASTERS);
    public static final Node STAGE = new Node("command.stage", PermissionLevel.GAMEMASTERS);
    public static final Node DEBUG = new Node("command.debug", PermissionLevel.GAMEMASTERS);
    /** {@code /questlines lock} and the lock and reward freeze switches of the admin screen. */
    public static final Node LOCK = new Node("command.lock", PermissionLevel.GAMEMASTERS);
    /** {@code /questlines admin}: the read-only book of another player or team. Its actions also need their own node. */
    public static final Node ADMIN_VIEW = new Node("admin.view", PermissionLevel.GAMEMASTERS);
    /**
     * {@code /questlines playtest} and the playtest controls in the book: the book on a sandboxed copy of the player's own
     * progress. Editors may always playtest; the fallback is the editor's owner level.
     */
    public static final Node PLAYTEST = new Node("command.playtest", PermissionLevel.OWNERS);
    /** {@code /questlines stats}: completion counts and times of every quest. */
    public static final Node STATS = new Node("command.stats", PermissionLevel.GAMEMASTERS);

    // ------------------------------------------------------------------- world

    /** {@code /questlines block}: configure world blocks by command. */
    public static final Node BLOCK = new Node("command.block", PermissionLevel.GAMEMASTERS);
    /** Walk through quest barriers without the quest that opens them. */
    public static final Node BARRIER_BYPASS = new Node("barrier.bypass", PermissionLevel.GAMEMASTERS);

    /**
     * Whether the player may use the in-game editor: nobody while {@code editor.enabled} is off in the server config,
     * otherwise every player with {@link #hasEditorPermission editor permission}.
     */
    public static boolean canEdit(ServerPlayer player) {
        return QuestlinesServerConfig.EDITOR_ENABLED.get() && hasEditorPermission(player);
    }

    /**
     * Whether the player is an editor by permission, whether or not the editor is turned on: the singleplayer owner
     * always is, others need {@link #EDITOR}.
     */
    public static boolean hasEditorPermission(ServerPlayer player) {
        return player.level().getServer().isSingleplayerOwner(player.nameAndId()) || EDITOR.check(player);
    }

    /** Every node, for documentation, tests and {@link #declareAll()}. */
    public static final List<Node> ALL = List.of(OPEN, SHARE, PARTY_CREATE, PARTY_INVITE, PARTY_JOIN, PARTY_LEAVE,
            PARTY_LIST, PARTY_ADMIN, EDITOR, BACKUP, RELOAD, VALIDATE, EXPORT, IMPORT, PROGRESS, REWARDS, STAGE, DEBUG, LOCK,
            ADMIN_VIEW, PLAYTEST, STATS, BLOCK, BARRIER_BYPASS);

    /**
     * Declares every node to Knot's permission service, including nodes that are only {@link Node#check checked} and
     * never used as a command requirement (the editor, barrier bypass). NeoForge's permission API only knows nodes
     * declared before the server starts; an undeclared node always falls back to its operator level, so permission
     * mods could not grant it. Called while the commands are registered.
     */
    public static void declareAll() {
        ALL.forEach(Node::require);
    }

    private QuestlinesPermissions() {
    }
}
