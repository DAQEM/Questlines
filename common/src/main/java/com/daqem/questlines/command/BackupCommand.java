package com.daqem.questlines.command;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.book.files.LiveBook;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * {@code /questlines backup list|restore <id|latest>}: lists the backups the editor and importers made of the book
 * files, or puts one back and reloads.
 */
final class BackupCommand {

    private BackupCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("backup").requires(QuestlinesPermissions.BACKUP.require())
                .then(Commands.literal("list").executes(c -> backups(c.getSource(), null)))
                .then(Commands.literal("restore").then(Commands.argument("id", StringArgument.word())
                        .executes(c -> backups(c.getSource(), StringArgument.getString(c, "id")))));
    }

    /** Lists the backups when {@code restore} is null, else restores that one ({@code latest}: the newest). */
    private static int backups(CommandSourceStack source, @Nullable String restore) {
        try {
            BookFiles live = LiveBook.idleFiles();
            if (live == null) {
                source.sendFailure(Component.translatable("questlines.editor.busy"));
                return 0;
            }
            if (restore == null) {
                List<String> ids = live.list();
                source.sendSuccess(() -> ids.isEmpty() ? Component.translatable("questlines.command.backup.none")
                        : Component.translatable("questlines.command.backup.list", ids.size(), String.join(", ", ids)), false);
                return ids.size();
            }
            if (restore.equals("latest")) {
                List<String> ids = live.list();
                if (ids.isEmpty()) {
                    source.sendFailure(Component.translatable("questlines.command.backup.none"));
                    return 0;
                }
                restore = ids.getFirst();
            }
            String restored = restore;
            String backup = live.restore(restore);
            source.sendSuccess(() -> Component.translatable("questlines.command.backup.restored", restored, backup), true);
            return LiveBook.reload(source.getServer());
        } catch (BookFilesException e) {
            source.sendFailure(e.text());
            return 0;
        } catch (Exception e) {
            Questlines.API.LOGGER.warn("Backup command failed", e);
            source.sendFailure(Component.translatable("questlines.command.backup.failed", String.valueOf(e.getMessage())));
            return 0;
        }
    }
}
