package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.network.ServerboundPartyPacket;
import com.daqem.questlines.team.PartyScreens;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.PermissionLevel;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The syntax and permissions of each {@code /questlines} subtree, built on its own: one nested test class per command
 * class ({@link AdminCommand}, {@link BackupCommand}, ...). Running a command needs a server; parsing it does not.
 */
class SubcommandTreesTest {

    @Nested
    class AdminCommandTree {
        private final CommandTrees trees = CommandTrees.of(AdminCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines admin team <key>", "questlines admin team <key> <quest>",
                    "questlines admin <player>", "questlines admin <player> <quest>"), trees.usage());
            trees.assertRuns("questlines admin Alex");
            trees.assertRuns("questlines admin Alex pack:line/quest");
            trees.assertRuns("questlines admin team \"party:1234\" pack:line/quest");
            trees.assertRejected("questlines admin");
            trees.assertRejected("questlines admin team");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.ADMIN_VIEW, "admin");
        }
    }

    @Nested
    class BackupCommandTree {
        private final CommandTrees trees = CommandTrees.of(BackupCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines backup list", "questlines backup restore <id>"), trees.usage());
            trees.assertRuns("questlines backup list");
            trees.assertRuns("questlines backup restore 2026-12-30_10-00-00");
            trees.assertRejected("questlines backup restore");
            trees.assertRejected("questlines backup restore two words");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.BACKUP, "backup");
        }
    }

    @Nested
    class BlockCommandTree {
        private final CommandTrees trees = CommandTrees.of(BlockCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines block <pos> info", "questlines block <pos> set <setting> <value>",
                    "questlines block <pos> clear <setting>", "questlines block <pos> owner <player>"), trees.usage());
            trees.assertRuns("questlines block 1 64 -3 info");
            trees.assertRuns("questlines block ~ ~ ~ set quest pack:line/quest with spaces");
            trees.assertRuns("questlines block 0 0 0 clear quest");
            trees.assertRuns("questlines block 0 0 0 owner Alex");
            trees.assertRejected("questlines block 0 0 info");
            trees.assertRejected("questlines block 0 0 0 set quest");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.BLOCK, "block");
        }
    }

    @Nested
    class DebugCommandTree {
        private final CommandTrees trees = CommandTrees.of(DebugCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines debug objective <player> <quest>", "questlines debug trace <player> <quest>",
                    "questlines debug trace <player> <quest> <seconds>"), trees.usage());
            trees.assertRuns("questlines debug objective Alex pack:line/quest");
            trees.assertRuns("questlines debug trace @p pack:line/quest 3600");
            trees.assertRejected("questlines debug trace Alex pack:line/quest 0");
            trees.assertRejected("questlines debug trace Alex pack:line/quest 3601");
            trees.assertRejected("questlines debug objective Alex");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.DEBUG, "debug");
        }
    }

    @Nested
    class ImportExportCommandTree {
        private final CommandTrees imports = CommandTrees.of(ImportExportCommand.importBook());
        private final CommandTrees exports = CommandTrees.of(ImportExportCommand.export());

        @Test
        void importSyntax() {
            assertEquals(List.of("questlines import <importer>", "questlines import <importer> --dry-run",
                    "questlines import <importer> --dry-run <path>", "questlines import <importer> progress",
                    "questlines import <importer> progress <path>", "questlines import <importer> <path>"), imports.usage());
            imports.assertRuns("questlines import ftbquests");
            imports.assertRuns("questlines import ftbquests --dry-run config/ftbquests/quests");
            imports.assertRuns("questlines import ftbquests progress");
            imports.assertRuns("questlines import ftbquests some folder/with spaces");
            imports.assertRejected("questlines import");
        }

        @Test
        void exportSyntax() {
            assertEquals(List.of("questlines export lang", "questlines export schema", "questlines export docs"), exports.usage());
            exports.assertRuns("questlines export schema");
            exports.assertRejected("questlines export");
            exports.assertRejected("questlines export pdf");
        }

        @Test
        void permissions() {
            imports.assertRequires(QuestlinesPermissions.IMPORT, "import");
            exports.assertRequires(QuestlinesPermissions.EXPORT, "export");
        }
    }

    @Nested
    class LockCommandTree {
        private final CommandTrees trees = CommandTrees.of(LockCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines lock <targets> status", "questlines lock <targets> all on", "questlines lock <targets> all off",
                    "questlines lock <targets> rewards on", "questlines lock <targets> rewards off",
                    "questlines lock <targets> <quest> on", "questlines lock <targets> <quest> off"), trees.usage());
            trees.assertRuns("questlines lock @a status");
            trees.assertRuns("questlines lock Alex all on");
            trees.assertRuns("questlines lock Alex rewards off");
            trees.assertRuns("questlines lock @a pack:line/quest on");
            trees.assertRejected("questlines lock @a pack:line/quest");
            trees.assertRejected("questlines lock @a all maybe");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.LOCK, "lock");
        }
    }

    @Nested
    class PackmakerCommandTree {
        private final CommandTrees playtest = CommandTrees.of(PackmakerCommand.playtest());
        private final CommandTrees stats = CommandTrees.of(PackmakerCommand.stats());

        @Test
        void playtestSyntax() {
            assertEquals(List.of("questlines playtest start", "questlines playtest start fresh", "questlines playtest stop",
                    "questlines playtest status"), playtest.usage());
            playtest.assertRuns("questlines playtest start");
            playtest.assertRuns("questlines playtest start fresh");
            playtest.assertRuns("questlines playtest stop");
            playtest.assertRuns("questlines playtest status");
            playtest.assertRejected("questlines playtest");
            playtest.assertRejected("questlines playtest start empty");
            playtest.assertRejected("questlines playtest stop now");
        }

        @Test
        void statsSyntax() {
            assertEquals(List.of("questlines stats", "questlines stats <quest>"), stats.usage());
            stats.assertRuns("questlines stats");
            stats.assertRuns("questlines stats pack:line/quest");
            stats.assertRejected("questlines stats Not An Id");
            stats.assertRejected("questlines stats pack:line/quest extra");
        }

        @Test
        void permissions() {
            playtest.assertRequires(QuestlinesPermissions.PLAYTEST, "playtest");
            stats.assertRequires(QuestlinesPermissions.STATS, "stats");
        }

        @Test
        void playtestingIsForPlayersOnly() {
            for (String command : List.of("questlines playtest start", "questlines playtest start fresh",
                    "questlines playtest stop", "questlines playtest status")) {
                CommandSyntaxException error = assertThrows(CommandSyntaxException.class,
                        () -> playtest.dispatcher.execute(command, CommandTrees.source(PermissionLevel.OWNERS)), command);
                assertSame(CommandSourceStack.ERROR_NOT_PLAYER, error.getType(), command);
            }
        }
    }

    @Nested
    class PartyCommandTree {
        private final CommandTrees trees = CommandTrees.of(PartyCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines party", "questlines party create", "questlines party invite <player>",
                    "questlines party join <player>", "questlines party join <player> preview", "questlines party leave",
                    "questlines party leave preview", "questlines party list", "questlines party remove <player>"), trees.usage());
            trees.assertRuns("questlines party");
            trees.assertRuns("questlines party join Alex preview");
            trees.assertRuns("questlines party remove Steve");
            trees.assertRejected("questlines party invite");
        }

        @Test
        void everyActionHasItsOwnPermission() {
            trees.assertRequires(QuestlinesPermissions.PARTY_CREATE, "party", "create");
            trees.assertRequires(QuestlinesPermissions.PARTY_INVITE, "party", "invite");
            trees.assertRequires(QuestlinesPermissions.PARTY_JOIN, "party", "join");
            trees.assertRequires(QuestlinesPermissions.PARTY_LEAVE, "party", "leave");
            trees.assertRequires(QuestlinesPermissions.PARTY_LIST, "party", "list");
            trees.assertRequires(QuestlinesPermissions.PARTY_ADMIN, "party", "remove");
        }

        @Test
        void theScreenActionsNeedTheSubcommandPermissions() {
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.REFRESH), "party", "list");
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.CREATE), "party", "create");
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.INVITE), "party", "invite");
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.JOIN), "party", "join");
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.DECLINE), "party", "join");
            trees.assertRequires(PartyScreens.permission(ServerboundPartyPacket.Action.LEAVE), "party", "leave");
        }
    }

    @Nested
    class ProgressCommandTree {
        private final CommandTrees trees = CommandTrees.of(ProgressCommand.build());

        @Test
        void syntax() {
            List<String> usage = trees.usage();
            assertEquals(10, usage.size());
            assertEquals(List.of("questlines progress <targets> get all", "questlines progress <targets> get <target>",
                    "questlines progress <targets> get <target> <objective>",
                    "questlines progress <targets> set <target> <objective> <value>"), usage.subList(0, 4));
            trees.assertRuns("questlines progress @a get all");
            trees.assertRuns("questlines progress Alex set pack:line/quest logs 12");
            trees.assertRuns("questlines progress Alex complete pack:line/quest logs");
            trees.assertRuns("questlines progress @a reset all");
            trees.assertRejected("questlines progress Alex set pack:line/quest logs -1");
            trees.assertRejected("questlines progress Alex set pack:line/quest logs");
            trees.assertRejected("questlines progress Alex get");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.PROGRESS, "progress");
        }
    }

    @Nested
    class RewardsCommandTree {
        private final CommandTrees trees = CommandTrees.of(RewardsCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines rewards <targets> grant <quest>", "questlines rewards <targets> reset <quest>"), trees.usage());
            trees.assertRuns("questlines rewards @a grant pack:line/quest");
            trees.assertRuns("questlines rewards Alex reset pack:line/quest");
            trees.assertRejected("questlines rewards Alex grant");
            trees.assertRejected("questlines rewards Alex give pack:line/quest");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.REWARDS, "rewards");
        }
    }

    @Nested
    class ShareCommandTree {
        private final CommandTrees trees = CommandTrees.of(ShareCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines share <quest>"), trees.usage());
            trees.assertRuns("questlines share pack:line/quest");
            trees.assertRejected("questlines share");
        }

        @Test
        void everyoneMayShare() {
            trees.assertRequires(QuestlinesPermissions.SHARE, "share");
        }
    }

    @Nested
    class StageCommandTree {
        private final CommandTrees trees = CommandTrees.of(StageCommand.build());

        @Test
        void syntax() {
            assertEquals(List.of("questlines stage server list", "questlines stage server add <stage>", "questlines stage server remove <stage>",
                    "questlines stage team <member> list", "questlines stage team <member> add <stage>",
                    "questlines stage team <member> remove <stage>", "questlines stage <targets> list",
                    "questlines stage <targets> add <stage>", "questlines stage <targets> remove <stage>"), trees.usage());
            trees.assertRuns("questlines stage server add pack:iron_age");
            trees.assertRuns("questlines stage team Alex remove iron_age");
            trees.assertRuns("questlines stage @a list");
            trees.assertRejected("questlines stage server add");
        }

        @Test
        void permission() {
            trees.assertRequires(QuestlinesPermissions.STAGE, "stage");
        }
    }

    @Nested
    class ValidateCommandTree {
        private final CommandTrees problems = CommandTrees.of(ValidateCommand.problems());
        private final CommandTrees validate = CommandTrees.of(ValidateCommand.validate());

        @Test
        void syntax() {
            assertEquals(List.of("questlines problems"), problems.usage());
            assertEquals(List.of("questlines validate"), validate.usage());
            problems.assertRuns("questlines problems");
            validate.assertRejected("questlines validate everything");
        }

        @Test
        void permissions() {
            problems.assertRequires(QuestlinesPermissions.VALIDATE, "problems");
            validate.assertRequires(QuestlinesPermissions.VALIDATE, "validate");
        }
    }
}
